package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentInstructionsFactory;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentPolicyValidation;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.*;
import java.util.UUID;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.FundingAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.PaymentInstructions;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.PaymentPolicyFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.PaymentPolicyStore;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.SupportedBankRepository;

@Component @RequiredArgsConstructor
public class PaymentInstructionsFactoryImpl implements PaymentInstructionsFactory {
    private final FundingAccess access;
    private final PaymentPolicyValidation validation;
    private final PaymentPolicyStore store;
    private final SupportedBankRepository banks;

    /** Must join the future invoice issuance transaction so all locks survive until its commit. */
    @Transactional(propagation=Propagation.MANDATORY)
    @Override
    public PaymentInstructions create(UUID roomId) {
        var host = access.requireHost();
        store.room(host, roomId, true);
        var policy = store.policy(roomId, true);
        validation.configured(policy);
        var sources = store.lockSources(host, PaymentPolicyStore.sourceIds(policy));
        var cash = validation.source(sources, PaymentPolicyServiceImpl.id(policy.getCashDefault()), FundingType.CASH, policy.isAllowCash());
        var bank = validation.source(sources, PaymentPolicyServiceImpl.id(policy.getBankDefault()), FundingType.BANK, policy.isAllowTransfer());
        PaymentInstructions.BankRecipient bankRecipient = null;
        if (bank != null) {
            var details = bank.getBankDetails();
            var bankName = banks.findById(details.getBankCode()).orElseThrow(() ->
                    PaymentPolicyFailure.invalid("bankDefaultId", "Không tìm thấy thông tin ngân hàng hợp lệ.")).getName();
            bankRecipient = new PaymentInstructions.BankRecipient(bank.getId(), bank.getName(), details.getBankCode(),
                    bankName, details.getAccountNumber(), details.getAccountHolder());
        }
        return new PaymentInstructions(roomId, policy.getVersion(), policy.isAllowCash(), policy.isAllowTransfer(),
                cash == null ? null : new PaymentInstructions.CashRecipient(cash.getId(), cash.getName()), bankRecipient);
    }
}
