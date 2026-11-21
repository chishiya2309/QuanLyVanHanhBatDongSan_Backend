package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FundingFailure;
import static org.junit.jupiter.api.Assertions.*;

class FundingRequestsTest {
    final JsonMapper json=JsonMapper.builder().build();
    @Test void trimsAndPreservesAccountIdentity() {
        var c=FundingRequests.create(json.readTree("""
          {"name":"  VCB  ","type":"BANK","bankDetails":{"bankCode":" vcb ","accountNumber":"00123456","accountHolder":" Nguyễn Văn An "}}
          """));
        assertEquals("VCB",c.name());assertEquals("VCB",c.bankDetails().bankCode());
        assertEquals("00123456",c.bankDetails().accountNumber());assertEquals("Nguyễn Văn An",c.bankDetails().accountHolder());
    }
    @ParameterizedTest @ValueSource(strings={"{}","null","[]","{\"name\":123,\"type\":\"CASH\"}",
        "{\"name\":\"  \",\"type\":\"CASH\"}","{\"name\":\"a\",\"type\":\"OTHER\"}",
        "{\"name\":\"a\",\"type\":\"CASH\",\"active\":false}","{\"name\":\"a\",\"type\":\"CASH\",\"hostId\":\"x\"}"})
    void rejectsInvalidCreate(String body) {assertThrows(FundingFailure.class,()->FundingRequests.create(json.readTree(body)));}
    @ParameterizedTest @ValueSource(strings={"12345","12345678901234567890123456","00123x","１２３４５６","123 456"})
    void rejectsInvalidAccount(String account) {
        assertThrows(FundingFailure.class,()->FundingRequests.create(json.readTree("""
          {"name":"bank","type":"BANK","bankDetails":{"bankCode":"VCB","accountNumber":"%s","accountHolder":"A"}}
          """.formatted(account))));
    }
    @Test void patchDistinguishesMissingFromNull() {
        var nameOnly=FundingRequests.update(json.readTree("{\"name\":\"New\",\"version\":0}"));
        var clearBank=FundingRequests.update(json.readTree("{\"bankDetails\":null,\"version\":0}"));
        assertFalse(nameOnly.bankPresent());assertTrue(clearBank.bankPresent());assertNull(clearBank.bankDetails());
        assertThrows(FundingFailure.class,()->FundingRequests.update(json.readTree("{\"name\":null,\"version\":0}")));
    }
    @ParameterizedTest @ValueSource(strings={
        "{\"bankCode\":\"VCB\",\"accountNumber\":\"123456\"}",
        "{\"bankCode\":\"VCB\",\"accountNumber\":\"123456\",\"accountHolder\":\"  \"}",
        "{\"bankCode\":\"VCB\",\"accountNumber\":\"123456\",\"accountHolder\":null}",
        "{\"bankCode\":\"  \",\"accountNumber\":\"123456\",\"accountHolder\":\"A\"}",
        "{\"bankCode\":\"VCB\",\"accountNumber\":123456,\"accountHolder\":\"A\"}"})
    void requiresValidTextForEveryBankField(String bank) {
        assertThrows(FundingFailure.class,()->FundingRequests.create(json.readTree("{\"name\":\"Bank\",\"type\":\"BANK\",\"bankDetails\":"+bank+"}")));
    }
    @Test void nameAndAccountLengthBoundariesAreInclusive() {
        for(int length:new int[]{6,25}) {
            var body="{\"name\":\""+"Đ".repeat(100)+"\",\"type\":\"BANK\",\"bankDetails\":{\"bankCode\":\"VCB\",\"accountNumber\":\""+"0".repeat(length)+"\",\"accountHolder\":\"A\"}}";
            assertEquals(length,FundingRequests.create(json.readTree(body)).bankDetails().accountNumber().length());
        }
        assertThrows(FundingFailure.class,()->FundingRequests.create(json.readTree("{\"name\":\""+"Đ".repeat(101)+"\",\"type\":\"CASH\"}")));
    }
    @ParameterizedTest @ValueSource(strings={"{\"version\":0}","{\"name\":\"a\",\"version\":\"0\"}",
        "{\"name\":\"a\",\"version\":0.1}","{\"name\":\"a\",\"version\":-1}","{\"name\":\"a\",\"version\":9223372036854775808}",
        "{\"type\":\"BANK\",\"version\":0}","{\"name\":\"a\"}"})
    void rejectsInvalidPatch(String body) {assertThrows(FundingFailure.class,()->FundingRequests.update(json.readTree(body)));}
    @ParameterizedTest @ValueSource(strings={"{\"active\":false,\"confirmed\":true,\"version\":0}",
        "{\"active\":\"true\",\"confirmed\":true,\"version\":0}","{\"active\":true,\"confirmed\":false,\"version\":0}"})
    void rejectsInvalidStatus(String body) {assertThrows(FundingFailure.class,()->FundingRequests.status(json.readTree(body)));}
}
