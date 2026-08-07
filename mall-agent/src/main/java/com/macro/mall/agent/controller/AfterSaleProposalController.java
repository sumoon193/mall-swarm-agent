package com.macro.mall.agent.controller;

import com.macro.mall.agent.proposal.AfterSaleProposalService;
import com.macro.mall.agent.proposal.CreateProposalCommand;
import com.macro.mall.common.api.CommonResult;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/after-sale/proposals")
public class AfterSaleProposalController {
    private final AfterSaleProposalService service;

    public AfterSaleProposalController(AfterSaleProposalService service) {
        this.service = service;
    }

    @PostMapping
    public CommonResult<AfterSaleProposalView> create(
            @RequestBody CreateProposalCommand command) {
        return CommonResult.success(AfterSaleProposalView.from(service.create(command)));
    }

    @PostMapping("/{proposalId}/confirm")
    public CommonResult<AfterSaleProposalView> confirm(
            @PathVariable String proposalId,
            @RequestBody ConfirmProposalRequest request) {
        return CommonResult.success(AfterSaleProposalView.from(
                service.confirm(proposalId, request.expectedVersion())));
    }
}
