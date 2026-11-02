package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.repository.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AssetConditionRecord;
import java.util.UUID;

/** Deliberately exposes insertion only; UC17 never edits or deletes history. */
public interface AssetConditionRecordRepository extends Repository<AssetConditionRecord, UUID> {
    AssetConditionRecord save(AssetConditionRecord record);
}
