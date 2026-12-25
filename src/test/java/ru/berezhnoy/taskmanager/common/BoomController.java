package ru.berezhnoy.taskmanager.common;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class BoomController {

    @GetMapping("/api/test/boom")
    public void boom() {
        throw new IllegalStateException("controlled failure");
    }
}
