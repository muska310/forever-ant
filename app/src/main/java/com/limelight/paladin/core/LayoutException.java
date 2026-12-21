package com.limelight.paladin.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Thrown when a layout file is invalid. {@link #problems} lists every issue found. */
@SuppressWarnings("serial")
public final class LayoutException extends Exception {
    private static final long serialVersionUID = 1L;
    public final List<String> problems;

    public LayoutException(List<String> problems) {
        super(summary(problems));
        this.problems = Collections.unmodifiableList(new ArrayList<>(problems));
    }

    public LayoutException(String problem) {
        this(Collections.singletonList(problem));
    }

    private static String summary(List<String> p) {
        if (p.isEmpty()) return "Invalid layout";
        if (p.size() == 1) return p.get(0);
        return p.get(0) + " (and " + (p.size() - 1) + " more)";
    }
}
