package com.huntly.server.controller;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ReactAppControllerTest {
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ReactAppController()).build();

    @Test
    void publicGuideIsIndependentOfTheLoginAndApprovalPages() throws Exception {
        for (String path : new String[]{"/ai", "/ai/"}) {
            mvc.perform(get(path)).andExpect(status().isOk()).andExpect(forwardedUrl("/ai/index.html"));
        }
        for (String path : new String[]{"/", "/signin", "/ai/approve"}) {
            mvc.perform(get(path)).andExpect(forwardedUrl("/index.html"));
        }
    }
}
