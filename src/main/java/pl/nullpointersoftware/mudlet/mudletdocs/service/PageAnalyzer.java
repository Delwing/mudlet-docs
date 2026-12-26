package pl.nullpointersoftware.mudlet.mudletdocs.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import pl.nullpointersoftware.mudlet.mudletdocs.model.LuaDescriptor;
import pl.nullpointersoftware.mudlet.mudletdocs.service.parsers.FunctionNameParser;
import pl.nullpointersoftware.mudlet.mudletdocs.service.parsers.HeaderParser;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Pattern;

@RequiredArgsConstructor
@Component
public class PageAnalyzer {

    private static final Pattern CODE = Pattern.compile(
            "(?i)<(/?)(syntaxhighlight|source|pre)(?=\\s|/?>)[^>]*?(/?)>");

    private final HeaderParser headerParser;
    private final FunctionNameParser functionNameParser;

    public Set<LuaDescriptor> analyze(String wikiText) {
        Set<LuaDescriptor> descriptors = new LinkedHashSet<>();
        LuaDescriptor current = null;
        String codeTag = null;
        for (String line : wikiText.split("\\R")) {
            boolean inExample = codeTag != null;
            var tags = CODE.matcher(line);
            while (tags.find()) {
                String tag = tags.group(2);
                if (codeTag == null && tags.group(1).isEmpty()) {
                    inExample = true;
                    if (tags.group(3).isEmpty()) {
                        codeTag = tag;
                    }
                } else if (!tags.group(1).isEmpty() && tag.equalsIgnoreCase(codeTag)) {
                    codeTag = null;
                }
            }
            if (inExample) {
                if (current != null) {
                    current.getDocLines().add(line);
                }
            } else if (headerParser.canExtract(line)) {
                current = headerParser.parse(current, line);
                descriptors.add(current);
            } else if (current != null && !functionNameParser.accept(current, line)) {
                current.getDocLines().add(line);
            }
        }
        return descriptors;
    }
}
