package pl.nullpointersoftware.mudlet.mudletdocs.service.parsers;

import org.springframework.stereotype.Component;
import pl.nullpointersoftware.mudlet.mudletdocs.model.LuaDescriptor;
import pl.nullpointersoftware.mudlet.mudletdocs.service.LuaSignature;
import pl.nullpointersoftware.mudlet.mudletdocs.service.extractors.PlainExtractor;

import java.util.List;
import java.util.regex.Pattern;

@Component
public class FunctionNameParser {

    private static final Pattern CALL = Pattern.compile(
            "^(?:[^()]+? = )?([\\w.:]+)\\s*\\([^()]*\\)$");

    public boolean accept(LuaDescriptor descriptor, String line) {
        String text = PlainExtractor.FUNCTION_SIGNATURE.extract(line);
        if (text == null) {
            return false;
        }
        text = text.replaceAll("</?nowiki>", "").trim();
        List<String> names = List.of(descriptor.getFunctionName().split(",\\s*"));
        String[] alternatives = text.split("(?<=\\)) or ");
        // Validate the whole line before recording anything. A definition can also be a usage example.
        for (int i = 0; i < alternatives.length; i++) {
            String alternative = alternatives[i];
            if (i > 0 && names.size() > 1 && names.contains(alternative)) {
                continue; // Paired shorthand such as "string.find(...) or utf8.find".
            }
            var call = CALL.matcher(alternative);
            if (!call.matches() || !names.contains(call.group(1)) || !LuaSignature.hasValidParameters(alternative)) {
                return false;
            }
        }
        if (descriptor.getFunctionSignature() == null) {
            descriptor.setFunctionSignature(alternatives[0]);
        } else {
            descriptor.getOverloads().add(alternatives[0]);
        }
        for (int i = 1; i < alternatives.length; i++) {
            descriptor.getOverloads().add(alternatives[i]);
        }
        return true;
    }
}
