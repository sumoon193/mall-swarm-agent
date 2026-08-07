package com.macro.mall.controller;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Pattern;

final class MinioObjectNames {
    private static final Pattern SAFE_EXTENSION = Pattern.compile("[A-Za-z0-9]{1,10}");
    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9]{6,64}");

    private MinioObjectNames() {
    }

    static String create(String originalFilename, LocalDate date, String generatedId) {
        if (!SAFE_ID.matcher(generatedId).matches()) {
            throw new IllegalArgumentException("generated object id is invalid");
        }
        String filename = originalFilename == null ? "" : originalFilename.replace('\\', '/');
        int separator = filename.lastIndexOf('/');
        if (separator >= 0) {
            filename = filename.substring(separator + 1);
        }
        String extension = "";
        int dot = filename.lastIndexOf('.');
        if (dot >= 0 && dot < filename.length() - 1) {
            String candidate = filename.substring(dot + 1);
            if (SAFE_EXTENSION.matcher(candidate).matches()) {
                extension = "." + candidate.toLowerCase(Locale.ROOT);
            }
        }
        return date.format(DateTimeFormatter.BASIC_ISO_DATE) + "/" + generatedId + extension;
    }
}
