# BÁO CÁO KIỂM THỬ HIỆU NĂNG API (k6) — SMOKE TEST (5 Core API Groups)

> **Base URL:** `http://127.0.0.1:8080`  
> **Thời điểm chạy:** 2026-12-20T02:26:27.480Z  
> **Ngưỡng Rubric TC2.5:** `http_req_failed < 1%` · `http_req_duration p(95) < 500ms`

## Kết quả tổng hợp

| Chỉ số | Giá trị đo thực tế | Ngưỡng mục tiêu | Trạng thái |
|---|---:|---:|---|
| Tổng số HTTP requests | **38** | — | OK |
| Throughput (RPS) | **13.33 req/s** | — | OK |
| Tỉ lệ lỗi (`http_req_failed`) | **0.00%** | < 1.00% | **PASS** |
| Tỉ lệ assertions đạt (`checks`) | **100.00%** | > 99.00% | **PASS** |
| Thời gian phản hồi trung bình (`avg`) | **34.77 ms** | — | OK |
| Thời gian phản hồi `p(50)` (median) | **16.69 ms** | — | OK |
| Thời gian phản hồi `p(95)` | **77.79 ms** | < 500.00 ms | **PASS** |
| Thời gian phản hồi `p(99)` | **N/A ms** | < 1000.00 ms | **PASS** |
| Thời gian phản hồi tối đa (`max`) | **404.25 ms** | — | OK |
