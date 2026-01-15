package com.torrent4j.utils;

import java.nio.file.Files;
import java.nio.file.Path;

public class FileUtils {
    public static byte[] readAllBytes(Path path) {
        try {
            return Files.readAllBytes(path);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
