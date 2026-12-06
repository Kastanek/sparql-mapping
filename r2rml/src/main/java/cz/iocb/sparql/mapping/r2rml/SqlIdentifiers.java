package cz.iocb.sparql.mapping.r2rml;

import java.util.ArrayList;
import java.util.List;


/** Parses the SQL identifiers carried in rr:tableName and column properties. */
final class SqlIdentifiers
{
    private SqlIdentifiers()
    {
    }


    static List<String> parseQualifiedName(String value) throws R2RMLSyntaxException
    {
        if(value == null || value.isBlank())
            throw new R2RMLSyntaxException("SQL identifier is empty");

        List<String> parts = new ArrayList<>(3);
        int index = 0;

        while(true)
        {
            index = skipWhitespace(value, index);
            if(index == value.length())
                throw malformed(value);

            StringBuilder part = new StringBuilder();
            if(value.charAt(index) == '"')
            {
                index++;
                boolean closed = false;

                while(index < value.length())
                {
                    char c = value.charAt(index++);
                    if(c != '"')
                    {
                        part.append(c);
                    }
                    else if(index < value.length() && value.charAt(index) == '"')
                    {
                        part.append('"');
                        index++;
                    }
                    else
                    {
                        closed = true;
                        break;
                    }
                }

                if(!closed || part.isEmpty())
                    throw malformed(value);
            }
            else
            {
                int start = index;
                while(index < value.length() && value.charAt(index) != '.'
                        && !Character.isWhitespace(value.charAt(index)))
                    index++;

                String identifier = value.substring(start, index);
                if(!isRegularIdentifier(identifier))
                    throw malformed(value);
                part.append(foldCase(identifier));
            }

            parts.add(part.toString());
            index = skipWhitespace(value, index);

            if(index == value.length())
                return parts;

            if(value.charAt(index) != '.')
                throw malformed(value);

            index++;
        }
    }


    static String parseColumnName(String value) throws R2RMLSyntaxException
    {
        List<String> parts = parseQualifiedName(value);
        if(parts.size() != 1)
            throw new R2RMLSyntaxException("column name must not be qualified: '" + value + "'");
        return parts.get(0);
    }



    /**
     * PostgreSQL folds a regular identifier to lower case, but only its ASCII letters in a multibyte encoding: the
     * name {@code ÉCOLE} is {@code École}.
     */
    private static String foldCase(String identifier)
    {
        StringBuilder folded = new StringBuilder(identifier.length());

        for(int index = 0; index < identifier.length(); index++)
        {
            char c = identifier.charAt(index);
            folded.append(c >= 'A' && c <= 'Z' ? (char) (c - 'A' + 'a') : c);
        }

        return folded.toString();
    }


    private static boolean isRegularIdentifier(String value)
    {
        if(value.isEmpty() || !isIdentifierStart(value.codePointAt(0)))
            return false;

        for(int offset = Character.charCount(value.codePointAt(0)); offset < value.length();)
        {
            int codePoint = value.codePointAt(offset);
            if(!isIdentifierPart(codePoint))
                return false;
            offset += Character.charCount(codePoint);
        }

        return true;
    }


    private static boolean isIdentifierStart(int codePoint)
    {
        return Character.isLetter(codePoint) || Character.getType(codePoint) == Character.LETTER_NUMBER
                || codePoint == '_';
    }


    private static boolean isIdentifierPart(int codePoint)
    {
        if(isIdentifierStart(codePoint))
            return true;

        int type = Character.getType(codePoint);

        return type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK
                || type == Character.DECIMAL_DIGIT_NUMBER || type == Character.CONNECTOR_PUNCTUATION
                || type == Character.FORMAT;
    }


    private static int skipWhitespace(String value, int index)
    {
        while(index < value.length() && Character.isWhitespace(value.charAt(index)))
            index++;
        return index;
    }


    private static R2RMLSyntaxException malformed(String value)
    {
        return new R2RMLSyntaxException("malformed SQL identifier '" + value + "'");
    }
}
