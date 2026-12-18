package com.warmwinter.api;

import com.warmwinter.api.Models.Need;
import com.warmwinter.api.Models.NeedRequest;
import com.warmwinter.api.Models.PledgeRequest;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/needs")
public class NeedController {

    private final NeedService service;

    public NeedController(NeedService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Need create(@RequestBody NeedRequest request) {
        return service.create(request);
    }

    @GetMapping
    public List<Need> listOpen() {
        return service.listOpen();
    }

    @GetMapping("/{id}")
    public Need get(@PathVariable String id) {
        return service.get(id);
    }

    @PostMapping("/{id}/pledges")
    public Models.PledgeResult pledge(@PathVariable String id, @RequestBody PledgeRequest request) {
        return service.pledge(id, request);
    }
}