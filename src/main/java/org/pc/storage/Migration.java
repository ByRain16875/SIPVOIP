package org.pc.storage;

import java.util.List;
import java.util.Objects;

public class Migration {
    private final int version;
    private final String description;
    private final List<String> statements;

    public Migration(int version, String description, List<String> statements) {
        if (version <= 0) {
            throw new IllegalArgumentException("version must be positive");
        }
        this.version = version;
        this.description = Objects.requireNonNull(description, "description");
        this.statements = List.copyOf(Objects.requireNonNull(statements, "statements"));
    }

    public int version() {
        return version;
    }

    public String description() {
        return description;
    }

    public List<String> statements() {
        return statements;
    }
}
