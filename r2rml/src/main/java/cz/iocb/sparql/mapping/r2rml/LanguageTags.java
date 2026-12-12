package cz.iocb.sparql.mapping.r2rml;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.apache.jena.langtagx.LangTagX;


/** Checks rr:language against the bundled IANA registry after Jena checks the tag syntax. */
final class LanguageTags
{
    private static final Map<String, Set<String>> REGISTRY = readRegistry();


    private LanguageTags()
    {
    }


    static boolean valid(String tag)
    {
        if(!LangTagX.checkLanguageTag(tag))
            return false;

        String lower = tag.toLowerCase(Locale.ROOT);
        if(lower.startsWith("x-") || registered("grandfathered", lower) || registered("redundant", lower))
            return true;

        String[] parts = lower.split("-");
        if(!registered("language", parts[0]))
            return false;

        Set<String> variants = new HashSet<>();
        Set<String> extensions = new HashSet<>();
        for(int i = 1; i < parts.length; i++)
        {
            String part = parts[i];
            if(part.equals("x"))
                break;
            if(part.length() == 1)
            {
                if(!extensions.add(part))
                    return false;
                continue;
            }

            // Extension values have their own vocabularies, outside the subtag registry.
            if(!extensions.isEmpty())
                continue;

            if(part.length() == 2 || part.length() == 3 && Character.isDigit(part.charAt(0)))
            {
                if(!registered("region", part))
                    return false;
            }
            else if(part.length() == 3)
            {
                if(!registered("extlang", part))
                    return false;
            }
            else if(part.length() == 4 && Character.isLetter(part.charAt(0)))
            {
                if(!registered("script", part))
                    return false;
            }
            else if(!registered("variant", part) || !variants.add(part))
                return false;
        }
        return true;
    }


    private static boolean registered(String type, String value)
    {
        return REGISTRY.get(type).contains(value);
    }


    private static Map<String, Set<String>> readRegistry()
    {
        Map<String, Set<String>> registry = new HashMap<>();
        try(BufferedReader reader = new BufferedReader(new InputStreamReader(
                LanguageTags.class.getResourceAsStream("/r2rml-language-subtags.txt"), StandardCharsets.US_ASCII)))
        {
            for(String line; (line = reader.readLine()) != null;)
            {
                if(line.startsWith("#"))
                    continue;

                String[] fields = line.split(" ");
                registry.computeIfAbsent(fields[0], key -> new HashSet<>())
                        .addAll(Arrays.asList(fields).subList(1, fields.length));
            }
        }
        catch(IOException e)
        {
            throw new ExceptionInInitializerError(e);
        }
        return registry;
    }
}
