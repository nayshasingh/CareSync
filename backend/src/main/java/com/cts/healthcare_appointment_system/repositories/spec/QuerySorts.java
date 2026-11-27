package com.cts.healthcare_appointment_system.repositories.spec;

import java.util.Map;

import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.http.HttpStatus;

import com.cts.healthcare_appointment_system.error.ApiException;

public final class QuerySorts {

    private QuerySorts() {
    }

    public static Sort of(String sortBy, String sortDir, Map<String, String> allowedFields) {
        String property = allowedFields.get(sortBy);
        if (property == null) {
            throw new ApiException("Invalid sort field: " + sortBy, HttpStatus.BAD_REQUEST);
        }

        Direction direction = switch (sortDir == null ? "" : sortDir.toLowerCase()) {
            case "asc" -> Direction.ASC;
            case "desc" -> Direction.DESC;
            default -> throw new ApiException("Invalid sort direction: " + sortDir, HttpStatus.BAD_REQUEST);
        };

        return Sort.by(direction, property);
    }
}
