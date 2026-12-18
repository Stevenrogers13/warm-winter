package com.warmwinter.api;

import com.warmwinter.api.Models.PendingPledge;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/pledges")
public class PledgeController {

    private final NeedService service;

    public PledgeController(NeedService service) {
        this.service = service;
    }

    @GetMapping("/pending")
    public List<PendingPledge> pending() {
        return service.pendingPledges();
    }

    @PostMapping("/{needId}/{pledgeId}/received")
    public Map<String, Object> received(@PathVariable String needId, @PathVariable String pledgeId) {
        return service.markReceived(needId, pledgeId);
    }
}
