package pl.nullpointersoftware.mudlet.mudletdocs.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public record LuaSignature(String name, List<Parameter> parameters) {
    private static final Set<String> KEYWORDS = Set.of(
            "and", "break", "do", "else", "elseif", "end", "false", "for", "function", "if",
            "in", "local", "nil", "not", "or", "repeat", "return", "then", "true", "until", "while");

    public static boolean hasValidParameters(String signature) {
        return parse(signature).parameters().stream().map(Parameter::name)
                .allMatch(name -> name.equals("...") ||
                        (name.matches("[a-zA-Z_][a-zA-Z_0-9]*") && !KEYWORDS.contains(name)));
    }

    record Parameter(String name, boolean optional) {
        String annotation() {
            return name + (optional ? "?" : "");
        }
    }

    static LuaSignature parse(String signature) {
        String text = signature.replaceAll("</?nowiki>", "").replace('-', '_').trim();
        int open = text.indexOf('(');
        String name = (open < 0 ? text : text.substring(0, open)).replaceFirst("^.*=\\s*", "").trim();
        List<Parameter> parameters = new ArrayList<>();
        int close = text.lastIndexOf(')');
        if (open < 0 || close < open) {
            return new LuaSignature(name, parameters);
        }

        // Brackets can span several arguments or begin before the comma in "a[, b]".
        String args = text.substring(open + 1, close)
                // "arg-1, … arg-n", "table1, …, tableN" and similar numbered ranges.
                .replaceAll("\\b(\\w*?)1,\\s*(?:…|\\.{3}),?\\s*\\1[nN]$", "...")
                // "variable[, value][, value...]" permits zero or more values.
                .replaceAll("\\[,\\s*(\\w+)\\]\\[,\\s*\\1\\.{3}\\]$", ", ...");
        int depth = 0;
        for (String part : args.split(",")) {
            boolean optional = false;
            StringBuilder token = new StringBuilder();
            for (char c : part.toCharArray()) {
                if (c == '[') {
                    depth++;
                } else if (c == ']') {
                    depth = Math.max(0, depth - 1);
                } else if (!token.isEmpty() || !Character.isWhitespace(c)) {
                    if (token.isEmpty()) {
                        optional = depth > 0;
                    }
                    token.append(c);
                }
            }
            String arg = token.toString().split("=", 2)[0].trim().replaceAll("\\s+", "_");
            if (arg.startsWith("...") || arg.startsWith("…") || arg.equals("···")) {
                parameters.add(new Parameter("...", false));
                break;
            }
            if (!arg.isEmpty()) {
                parameters.add(new Parameter(arg, optional));
            }
        }
        return new LuaSignature(name, parameters);
    }

    String declaration() {
        return name + parameters.stream().map(Parameter::name).collect(Collectors.joining(", ", "(", ")"));
    }

    String overload() {
        return parameters.stream().map(p -> p.annotation() + ": any")
                .collect(Collectors.joining(", ", "---@overload fun(", ")\n"));
    }
}
