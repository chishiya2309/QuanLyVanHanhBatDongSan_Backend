#!/usr/bin/env python3
"""
Extract black-box test cases from RentOps Excel workbooks, index automated
BE/FE/E2E test files, and verify two-way traceability in RTM.md.

Usage:
  python extract_blackbox_rtm.py --extract [--out summary.json]
  python extract_blackbox_rtm.py --verify
  python extract_blackbox_rtm.py --check-rtm ../RTM.md
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from collections import Counter, defaultdict
from pathlib import Path
from typing import Any

import openpyxl

ROOT_DIR = Path(__file__).resolve().parents[4]  # d:\Workspace\TLCN
TEST_DIR = ROOT_DIR / "Test"
BE_TEST_DIR = ROOT_DIR / "quan_ly_van_hanh_bat_dong_san_backend" / "src" / "test" / "java"
FE_TEST_DIR = ROOT_DIR / "quan_ly_van_hanh_bat_dong_san_frontend" / "tests"
DEFAULT_RTM_PATH = ROOT_DIR / "quan_ly_van_hanh_bat_dong_san_backend" / "docs" / "testing" / "RTM.md"

MASTER_WORKBOOK = TEST_DIR / "Kiểm thử hộp đen.xlsx"
SEPARATE_WORKBOOKS = {
    "UC13": TEST_DIR / "UC13_Testcases_Khai_Bao_Phong_Va_Tang.xlsx",
    "UC24": TEST_DIR / "UC24_Testcases_Lap_Va_Cap_Nhat_Hop_Dong_Dat_Coc.xlsx",
    "UC25": TEST_DIR / "UC25_Testcases_Huy_Dat_Coc.xlsx",
    "UC27": TEST_DIR / "UC27_Testcases_Lap_Va_Cap_Nhat_Hop_Dong_Thue.xlsx",
    "UC31": TEST_DIR / "UC31_Testcases_Thanh_Ly_Hop_Dong_Thue.xlsx",
}

TC_SHEET_RE = re.compile(r"^(UC\d+)_([A-Z0-9]+)_(\d+)$", re.IGNORECASE)
LINK_ONLY_SHEETS = {"UC24", "UC25", "UC27", "UC31"}
META_SHEETS = {
    "Danh sách usecase",
    "Testcase_Template",
    "BugReportTemplate",
    "Các loại testcase cho web",
    "Summary",
}


def _clean(value: Any) -> str:
    if value is None:
        return ""
    return re.sub(r"\s+", " ", str(value)).strip()


def _normalize_status(raw: str) -> str:
    low = raw.lower().strip()
    if not low or "not executed" in low or "chưa" in low or low == "-":
        return "Not Executed"
    if "fail" in low or "lỗi" in low or "không đạt" in low:
        return "Fail"
    if "pass" in low or "đạt" in low:
        return "Pass"
    if "block" in low:
        return "Blocked"
    return raw.strip()


def _parse_tc_sheet(ws: Any, sheet_name: str, source_file: str) -> dict[str, Any]:
    match = TC_SHEET_RE.match(sheet_name)
    uc_id = match.group(1).upper() if match else sheet_name.split("_")[0].upper()
    category = match.group(2).upper() if match else "OTHER"

    tc_id = sheet_name
    description = ""
    qa_log = ""
    scenario = ""
    status = "Not Executed"
    tester = ""

    for row_idx, row in enumerate(ws.iter_rows(min_row=1, max_row=16, values_only=True), start=1):
        cells = [_clean(c) for c in row[:10]]
        for idx, cell in enumerate(cells):
            if not cell:
                continue
            low = cell.lower()
            next_val = next((c for c in cells[idx + 1 :] if c), "")
            if low == "mã test case" and next_val:
                tc_id = next_val
            elif low == "mô tả test case" and next_val:
                description = next_val
            elif low == "nhật ký qa" and next_val:
                qa_log = next_val
            elif low == "kịch bản kiểm thử" and next_val:
                scenario = next_val
            elif low == "người kiểm thử" and next_val and "ngày kiểm thử" not in next_val.lower():
                tester = next_val
            elif row_idx <= 7 and "trạng thái" in low:
                cand = _normalize_status(next_val)
                if cand in {"Pass", "Fail", "Blocked", "Not Executed"}:
                    status = cand

        # Fallback: check explicit Pass/Fail cell on row 6
        if row_idx == 6 and status == "Not Executed":
            for cell in cells:
                if cell.lower() in {"pass", "fail", "blocked", "passed", "failed"}:
                    status = _normalize_status(cell)
                    break

    return {
        "tc_id": tc_id,
        "sheet_name": sheet_name,
        "uc_id": uc_id,
        "category": category,
        "description": description,
        "qa_log": qa_log,
        "scenario": scenario,
        "tester": tester,
        "status": status,
        "source_file": source_file,
    }


def extract_all_excel() -> dict[str, Any]:
    master_tcs: dict[str, dict[str, Any]] = {}
    separate_tcs: dict[str, dict[str, Any]] = {}
    skipped_sheets: list[str] = []

    if MASTER_WORKBOOK.exists():
        wb = openpyxl.load_workbook(MASTER_WORKBOOK, read_only=True, data_only=True)
        for name in wb.sheetnames:
            if name in META_SHEETS or name in LINK_ONLY_SHEETS:
                continue
            if not TC_SHEET_RE.match(name):
                skipped_sheets.append(f"{MASTER_WORKBOOK.name}::{name}")
                continue
            tc = _parse_tc_sheet(wb[name], name, MASTER_WORKBOOK.name)
            master_tcs[tc["sheet_name"]] = tc
        wb.close()

    for uc_id, path in SEPARATE_WORKBOOKS.items():
        if not path.exists():
            continue
        wb = openpyxl.load_workbook(path, read_only=True, data_only=True)
        for name in wb.sheetnames:
            if name in META_SHEETS:
                continue
            if not TC_SHEET_RE.match(name):
                skipped_sheets.append(f"{path.name}::{name}")
                continue
            tc = _parse_tc_sheet(wb[name], name, path.name)
            separate_tcs[tc["sheet_name"]] = tc
        wb.close()

    # Reconcile UC13 (master has 64, separate file has 68)
    master_uc13 = {k for k, v in master_tcs.items() if v["uc_id"] == "UC13"}
    separate_uc13 = {k for k, v in separate_tcs.items() if v["uc_id"] == "UC13"}
    uc13_only_in_separate = sorted(separate_uc13 - master_uc13)
    uc13_only_in_master = sorted(master_uc13 - separate_uc13)

    # Canonical union: keep master for executed status when present, add separate-only TCs
    canonical: dict[str, dict[str, Any]] = {}
    for k, v in separate_tcs.items():
        canonical[k] = v
    for k, v in master_tcs.items():
        # Prefer master if it has actual execution status or is non-UC13
        if k not in canonical or v["status"] != "Not Executed":
            canonical[k] = v

    by_uc: dict[str, list[dict[str, Any]]] = defaultdict(list)
    for tc in sorted(canonical.values(), key=lambda x: (x["uc_id"], x["sheet_name"])):
        by_uc[tc["uc_id"]].append(tc)

    uc_stats = {}
    for uc_id, items in sorted(by_uc.items()):
        uc_stats[uc_id] = {
            "total": len(items),
            "categories": dict(sorted(Counter(i["category"] for i in items).items())),
            "statuses": dict(sorted(Counter(i["status"] for i in items).items())),
            "sources": sorted({i["source_file"] for i in items}),
        }

    return {
        "total_canonical_tcs": len(canonical),
        "master_tc_count": len(master_tcs),
        "separate_tc_count": len(separate_tcs),
        "uc13_diff": {
            "master_count": len(master_uc13),
            "separate_count": len(separate_uc13),
            "only_in_separate": uc13_only_in_separate,
            "only_in_master": uc13_only_in_master,
        },
        "skipped_sheets": skipped_sheets,
        "uc_stats": uc_stats,
        "test_cases": sorted(canonical.values(), key=lambda x: (x["uc_id"], x["sheet_name"])),
    }


def index_automated_tests() -> dict[str, Any]:
    be_files: list[dict[str, Any]] = []
    if BE_TEST_DIR.exists():
        for path in sorted(BE_TEST_DIR.rglob("*Test*.java")):
            text = path.read_text(encoding="utf-8", errors="ignore")
            methods = re.findall(r"@Test[\s\S]{0,200}?\bvoid\s+(\w+)\s*\(", text)
            rel = path.relative_to(ROOT_DIR).as_posix()
            be_files.append({"path": rel, "name": path.name, "test_count": len(methods), "methods": methods[:15]})

    fe_unit_files: list[dict[str, Any]] = []
    fe_e2e_files: list[dict[str, Any]] = []
    if FE_TEST_DIR.exists():
        for path in sorted(FE_TEST_DIR.rglob("*.test.*")):
            text = path.read_text(encoding="utf-8", errors="ignore")
            cases = re.findall(r"\b(?:it|test)\s*\(\s*['\"`]([^'\"`]+)['\"`]", text)
            rel = path.relative_to(ROOT_DIR).as_posix()
            fe_unit_files.append({"path": rel, "name": path.name, "test_count": len(cases), "cases": cases[:10]})

        browser_dir = FE_TEST_DIR / "browser"
        if browser_dir.exists():
            for path in sorted(browser_dir.glob("*.mjs")):
                rel = path.relative_to(ROOT_DIR).as_posix()
                fe_e2e_files.append({"path": rel, "name": path.name})

    return {
        "be_file_count": len(be_files),
        "be_method_count": sum(f["test_count"] for f in be_files),
        "fe_unit_file_count": len(fe_unit_files),
        "fe_unit_case_count": sum(f["test_count"] for f in fe_unit_files),
        "fe_e2e_file_count": len(fe_e2e_files),
        "be_files": be_files,
        "fe_unit_files": fe_unit_files,
        "fe_e2e_files": fe_e2e_files,
    }


def check_rtm(rtm_path: Path) -> int:
    if not rtm_path.exists():
        print(f"[FAIL] RTM file not found: {rtm_path}", file=sys.stderr)
        return 1

    content = rtm_path.read_text(encoding="utf-8")
    excel_data = extract_all_excel()

    # 1. Verify 100% of canonical Excel TC IDs appear in RTM.md
    rtm_tc_ids = set(re.findall(r"\bUC\d+_[A-Z0-9]+_\d+\b", content))
    expected_ids = {tc["sheet_name"] for tc in excel_data["test_cases"]}
    missing_ids = sorted(expected_ids - rtm_tc_ids)
    uc46_ids = sorted(set(re.findall(r"\bUC46_[A-Z0-9]+_\d+\b", content)))

    # 2. Verify all referenced test file paths exist in workspace
    file_refs = sorted(
        set(
            re.findall(
                r"(quan_ly_van_hanh_bat_dong_san_(?:backend|frontend)/[^\s|`\)\]]+\.(?:java|tsx|ts|mjs))",
                content,
            )
        )
    )
    broken_refs = [ref for ref in file_refs if not (ROOT_DIR / ref).exists()]

    # 3. Count Automated vs Manual rows in RTM detail tables
    # Rows have format: | AC-... | ... | UCxx_... | ... | ... | Automated/Manual | ... |
    automated_tcs = 0
    manual_tcs = 0
    for line in content.splitlines():
        if not line.startswith("| AC-"):
            continue
        cols = [c.strip() for c in line.strip("|").split("|")]
        if len(cols) < 6:
            continue
        row_tcs = re.findall(r"\bUC\d+_[A-Z0-9]+_\d+\b", cols[2])
        mode_col = cols[5].lower()
        if "automated" in mode_col:
            automated_tcs += len(row_tcs)
        elif "manual" in mode_col:
            manual_tcs += len(row_tcs)

    total_counted = automated_tcs + manual_tcs
    auto_pct = (automated_tcs / total_counted * 100.0) if total_counted else 0.0

    print("=== RTM Verification Report ===")
    print(f"Expected Excel TCs : {len(expected_ids)}")
    print(f"Found in RTM.md    : {len(rtm_tc_ids & expected_ids)} / {len(expected_ids)}")
    print(f"UC46 TCs in RTM.md : {len(uc46_ids)}")
    print(f"Missing Excel TCs  : {len(missing_ids)}")
    if missing_ids:
        print("  Sample missing:", missing_ids[:15])
    print(f"Referenced test files : {len(file_refs)} (broken: {len(broken_refs)})")
    if broken_refs:
        for b in broken_refs[:15]:
            print(f"  [BROKEN] {b}")
    print(f"RTM Row Automation : {automated_tcs}/{total_counted} ({auto_pct:.1f}%)")

    ok = (not missing_ids) and (not broken_refs) and (len(uc46_ids) >= 15) and (auto_pct >= 70.0)
    print("RESULT:", "[PASS]" if ok else "[FAIL]")
    return 0 if ok else 1


def main() -> int:
    parser = argparse.ArgumentParser(description="RentOps Black-Box & RTM Extractor/Verifier")
    parser.add_argument("--extract", action="store_true", help="Extract all Excel TCs and index automated tests")
    parser.add_argument("--verify", action="store_true", help="Verify Excel extraction completeness")
    parser.add_argument("--check-rtm", type=Path, nargs="?", const=DEFAULT_RTM_PATH, help="Verify RTM.md traceability")
    parser.add_argument("--out", type=Path, help="Optional JSON output path for --extract")
    args = parser.parse_args()

    if args.check_rtm:
        return check_rtm(args.check_rtm)

    excel_data = extract_all_excel()
    auto_data = index_automated_tests()

    if args.out:
        args.out.parent.mkdir(parents=True, exist_ok=True)
        args.out.write_text(
            json.dumps({"excel": excel_data, "automated": auto_data}, ensure_ascii=False, indent=2),
            encoding="utf-8",
        )
        print(f"Wrote extraction JSON to {args.out}")

    print("=== RentOps Black-Box Excel Summary ===")
    print(f"Canonical Excel TCs : {excel_data['total_canonical_tcs']}")
    print(f"Master workbook TCs : {excel_data['master_tc_count']}")
    print(f"Separate files TCs  : {excel_data['separate_tc_count']}")
    print(f"UC13 diff (sep-mas) : +{len(excel_data['uc13_diff']['only_in_separate'])} "
          f"{excel_data['uc13_diff']['only_in_separate']}")
    print(f"Skipped non-TC tabs : {len(excel_data['skipped_sheets'])}")
    print("\nPer-UC Breakdown:")
    for uc_id, st in excel_data["uc_stats"].items():
        print(f"  {uc_id}: {st['total']:3d} TCs | cats={st['categories']} | status={st['statuses']}")

    print("\n=== Automated Test Inventory ===")
    print(f"BE JUnit files : {auto_data['be_file_count']} ({auto_data['be_method_count']} @Test methods)")
    print(f"FE Vitest files: {auto_data['fe_unit_file_count']} ({auto_data['fe_unit_case_count']} it/test cases)")
    print(f"FE Puppeteer   : {auto_data['fe_e2e_file_count']} E2E scripts")

    if args.verify and excel_data["skipped_sheets"]:
        print("[FAIL] Unexpected skipped sheets:", excel_data["skipped_sheets"], file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
