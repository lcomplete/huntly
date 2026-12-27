package com.huntly.server.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import springfox.documentation.annotations.ApiIgnore;

import javax.servlet.http.HttpServletResponse;

/**
 * @author lcomplete
 */
@Controller
@ApiIgnore
public class ReactAppController {
    @GetMapping("/")
    public String home(@RequestHeader(value = "Accept", defaultValue = "") String accept, HttpServletResponse response) {
        response.addHeader("Vary", "Accept");
        response.addHeader("Link", "</.well-known/oauth-protected-resource>; rel=\"service-desc\"; type=\"application/json\"");
        if (accept.contains("text/event-stream")) {
            response.setStatus(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
            response.setHeader("Allow", "POST");
            return null;
        }
        return getIndex();
    }

    @GetMapping({"/ai", "/ai/"})
    public String aiGuide() {
        return "forward:/ai/index.html";
    }

    @RequestMapping(value = {"/{x:[\\w\\-]+}", "/{x:^(?!api$).*$}/**/{y:[\\w\\-]+}"})
    public String getIndex() {
        return "forward:/index.html";
    }
}
