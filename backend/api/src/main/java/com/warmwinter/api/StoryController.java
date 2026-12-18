package com.warmwinter.api;

import com.warmwinter.api.StoryModels.FulfilledNeed;
import com.warmwinter.api.StoryModels.Story;
import com.warmwinter.api.StoryModels.StoryRequest;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/stories")
public class StoryController {

    private final StoryService service;

    public StoryController(StoryService service) {
        this.service = service;
    }

    @GetMapping
    public List<Story> list() {
        return service.list();
    }

    @GetMapping("/fulfilled")
    public List<FulfilledNeed> fulfilled() {
        return service.fulfilledWithoutStory();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Story create(@RequestBody StoryRequest request) {
        return service.create(request);
    }
}
