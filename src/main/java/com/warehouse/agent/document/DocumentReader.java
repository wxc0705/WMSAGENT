package com.warehouse.agent.document;

import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

public interface DocumentReader {
    boolean supports(MultipartFile file);

    String read(MultipartFile file) throws IOException;
}
