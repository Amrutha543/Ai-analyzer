package com.resumeanalyzer.dto;

/**
 * Contact details extracted from a resume via regex. Any field may be null
 * if it wasn't found.
 */
public record ContactInfo(
        String email,
        String phone,
        String linkedin,
        String github
) {
}
