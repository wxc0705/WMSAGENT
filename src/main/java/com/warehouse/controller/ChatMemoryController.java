package com.warehouse.controller;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;

@Controller
public class ChatMemoryController {

    @Autowired
    private ChatModel model;


}
