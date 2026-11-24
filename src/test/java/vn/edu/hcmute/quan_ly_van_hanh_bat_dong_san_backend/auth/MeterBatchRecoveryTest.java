package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

class MeterBatchRecoveryTest {
    @Test void uncertainCommitPreservesKnownSuccessAndDoesNotRetryOrProcessRemainder() {
        var writes=mock(MeterTransactions.class); var access=mock(MeterAccess.class);
        when(writes.create(any())).thenReturn(mock(MeterDtos.Item.class)).thenThrow(new DataAccessResourceFailureException("connection lost"));
        var service=new MeterService(writes,access);
        var result=service.batch(new MeterRequests.Batch(List.of(item(),item(),item())));
        assertEquals("INTERRUPTED",result.outcome()); assertEquals(1,result.saved());
        assertEquals(List.of("SAVED","UNKNOWN","NOT_PROCESSED"),result.results().stream().map(MeterDtos.Result::state).toList());
        verify(writes,times(2)).create(any());
    }
    @Test void knownBusinessFailuresContinueAndNoneSavedIsExplicit() {
        var writes=mock(MeterTransactions.class); var access=mock(MeterAccess.class);
        when(writes.create(any())).thenThrow(MeterFailure.conflict("PERIOD_LOCKED","locked"));
        var result=new MeterService(writes,access).batch(new MeterRequests.Batch(List.of(item(),item())));
        assertEquals("NONE_SAVED",result.outcome()); assertEquals(0,result.saved()); assertEquals(2,result.failed());
        assertTrue(result.results().stream().allMatch(r->r.status()==HttpStatus.CONFLICT.value()));
        verify(writes,times(2)).create(any());
    }
    private static ObjectNode item() {
        var node=new ObjectMapper().createObjectNode();
        node.put("periodId",UUID.randomUUID().toString());node.put("roomServiceId",UUID.randomUUID().toString());
        node.put("endIndex",0);node.put("version","a".repeat(64));return node;
    }
}
