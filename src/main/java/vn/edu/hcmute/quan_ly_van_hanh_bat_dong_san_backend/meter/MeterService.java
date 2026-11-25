package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.dao.*;
import java.util.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter.MeterDtos.*;

/** Nontransactional coordinator: results are added only after the transactional proxy has committed. */
@Service @RequiredArgsConstructor
public class MeterService {
    private final MeterTransactions writes;
    private final MeterAccess access;
    public Item create(MeterRequests.Create c) { return writes.create(c); }
    public Item correct(UUID id,MeterRequests.Correct c) { return writes.correct(id,c); }
    public Item confirmSegments(UUID periodId, UUID roomServiceId, MeterRequests.ConfirmSegments command) {
        return writes.confirmSegments(periodId, roomServiceId, command);
    }
    public BatchResult batch(MeterRequests.Batch batch) {
        access.require();
        if(batch==null || batch.items()==null || batch.items().isEmpty()) throw MeterFailure.invalid("items");
        Map<String,Integer> counts=new HashMap<>();
        for(var n:batch.items()) { try { var key=MeterRequests.id(n,"periodId")+":"+MeterRequests.id(n,"roomServiceId"); counts.merge(key,1,Integer::sum); } catch(MeterFailure ignored) {} }
        var results=new ArrayList<Result>(); boolean interrupted=false;
        for(int index=0;index<batch.items().size();index++) {
            var n=batch.items().get(index); UUID period=null,service=null;
            try { period=MeterRequests.id(n,"periodId"); service=MeterRequests.id(n,"roomServiceId"); } catch(MeterFailure ignored) {}
            if(interrupted) { results.add(new Result(index,period,service,"NOT_PROCESSED",null,null,"INTERRUPTED","Chưa xử lý; cần kiểm tra lại phiên và dữ liệu")); continue; }
            try {
                access.require();
                if(counts.getOrDefault(period+":"+service,0)>1) throw MeterFailure.conflict("DUPLICATE_ITEM","Các mục trùng kỳ–dịch vụ đều bị từ chối");
                var saved=writes.create(MeterRequests.create(n));
                results.add(new Result(index,period,service,"SAVED",saved,201,null,"Đã lưu chỉ số"));
            } catch(MeterFailure e) {
                results.add(new Result(index,period,service,"FAILED",null,e.getStatus().value(),e.getCode(),e.getMessage()));
                interrupted=e.getStatus().value()==401||e.getStatus().value()==403;
            } catch(RuntimeException e) {
                // Connection/transaction completion failures may have committed; never report a definite rollback.
                boolean unknown=e instanceof DataAccessResourceFailureException || e instanceof TransactionException;
                results.add(new Result(index,period,service,unknown?"UNKNOWN":"FAILED",null,500,
                        unknown?"COMMIT_UNKNOWN":"SAVE_FAILED",unknown?"Chưa xác định kết quả. Hãy tải lại để đối chiếu":"Không thể lưu mục này"));
                interrupted=unknown;
            }
        }
        int saved=(int)results.stream().filter(r->"SAVED".equals(r.state())).count();
        int failed=(int)results.stream().filter(r->"FAILED".equals(r.state())).count();
        return new BatchResult(interrupted?"INTERRUPTED":saved==results.size()?"ALL_SAVED":saved==0?"NONE_SAVED":"PARTIALLY_SAVED",saved,failed,List.copyOf(results));
    }
}
