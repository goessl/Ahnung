package ahnung.schema;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;



/**
 * Parses the schema text, the easiest thing that works:
 * <pre>
 * // comment
 * type Location { Text name }
 * type Event { Date timestamp, Location location }
 * type Person { Text forename, Text surname, Event birth, Event death }
 * </pre>
 * Each attribute is its value type and its name: Text, Number, Date or a type
 * of the same text, which may come later or be the type itself
 * ({@code Person father}). Separators (',' or ';') are optional. A colour
 * after an object type's name is that of its boxes in the graph
 * ({@code type Person #F0B2F7 { Text forename }}).
 * <p>
 * A '~' after Text, Number or Date says that agreeing on it doesn't make objects
 * the same, as many share it ({@code type Person { Text name, Text~ religion }}).
 * <p>
 * Attributes of evidence types are Text, Number or Date, a '!' after the value
 * type makes them required ({@code type ChurchRecord { Text! parish, Text page }}).
 * In a text with both kinds of types, evidence types are marked:
 * {@code evidence type ChurchRecord { Text! parish, Text page }}.
 */
final class SchemaParser {

    static final String TYPE_KEYWORD = "type";
    /** before {@link #TYPE_KEYWORD}, in a text with both kinds of types */
    static final String EVIDENCE_KEYWORD = "evidence";



    private enum Kind {
        IDENTIFIER, COLOR, OPEN, CLOSE, SEPARATOR, REQUIRED, IDENTIFYING, NOT_IDENTIFYING, END
    }

    private static final class Token {
        final Kind kind;
        final String text;
        final int line, column;

        Token(final Kind kind, final String text, final int line, final int column) {
            this.kind = kind;
            this.text = text;
            this.line = line;
            this.column = column;
        }

        String describe() {
            return kind==Kind.END ? "the end" : "'" + text + "'";
        }
    }

    private static final class RawAttribute {
        final Token valueType, mark, name;

        /** @param mark the '!', '=' or '~', null if there is none */
        RawAttribute(final Token valueType, final Token mark, final Token name) {
            this.valueType = valueType;
            this.mark = mark;
            this.name = name;
        }

        boolean is(final Kind kind) {
            return mark!=null && mark.kind==kind;
        }
    }

    private static final class RawType {
        /** whether it was marked as an evidence type */
        final boolean marked;
        final Token name, color;
        final List<RawAttribute> attributes = new ArrayList<>();

        /** @param color null if it has none */
        RawType(final boolean marked, final Token name, final Token color) {
            this.marked = marked;
            this.name = name;
            this.color = color;
        }
    }



    private final String text;
    private final boolean evidenceTypes;
    private int position = 0, line = 1, column = 1;
    private Token current;

    private SchemaParser(final String text, final boolean evidenceTypes) {
        this.text = text;
        this.evidenceTypes = evidenceTypes;
    }



    /**
     * @param evidenceTypes whether the text has evidence types: Text, Number and
     *        Date attributes, maybe required; else object types
     */
    static List<Type> parse(final String text, final boolean evidenceTypes) throws SchemaException {
        final SchemaParser parser = new SchemaParser(text, evidenceTypes);
        return parser.check(parser.parseRaw(false));
    }

    /**
     * @param text text with both kinds of types, evidence types marked
     * @param evidenceTypes whether to return the evidence types, else the
     *        object types
     */
    static List<Type> parseMarked(final String text, final boolean evidenceTypes) throws SchemaException {
        final SchemaParser parser = new SchemaParser(text, evidenceTypes);
        final List<RawType> raws = parser.parseRaw(true);
        raws.removeIf(raw -> raw.marked != evidenceTypes);
        return parser.check(raws);
    }



    private SchemaException error(final Token token, final String message) {
        return new SchemaException(message, token.line, token.column);
    }

    private char peek(final int ahead) {
        final int i = position + ahead;
        return i<text.length() ? text.charAt(i) : '\0';
    }

    private void step() {
        final char c = text.charAt(position++);
        if(c=='\n' || (c=='\r' && peek(0)!='\n')) {
            ++line;
            column = 1;
        } else if(c != '\r') {
            ++column;
        }
    }

    private void skipWhitespaceAndComments() throws SchemaException {
        while(position < text.length()) {
            final char c = peek(0);
            if(Character.isWhitespace(c)) {
                step();
            } else if(c=='/' && peek(1)=='/') {
                while(position<text.length() && peek(0)!='\n' && peek(0)!='\r') {
                    step();
                }
            } else if(c=='/' && peek(1)=='*') {
                final Token start = new Token(Kind.END, "/*", line, column);
                step();
                step();
                while(!(peek(0)=='*' && peek(1)=='/')) {
                    if(position >= text.length()) {
                        throw error(start, "Unterminated comment");
                    }
                    step();
                }
                step();
                step();
            } else {
                return;
            }
        }
    }

    private void advance() throws SchemaException {
        skipWhitespaceAndComments();
        final int start = position, l = line, col = column;
        if(position >= text.length()) {
            current = new Token(Kind.END, "", l, col);
            return;
        }
        final char c = peek(0);
        if(Character.isJavaIdentifierStart(c)) {
            while(position<text.length() && Character.isJavaIdentifierPart(peek(0))) {
                step();
            }
            current = new Token(Kind.IDENTIFIER, text.substring(start, position), l, col);
            return;
        }
        step();
        switch(c) {
            case '{':
                current = new Token(Kind.OPEN, "{", l, col);
                return;
            case '}':
                current = new Token(Kind.CLOSE, "}", l, col);
                return;
            case ',':
            case ';':
                current = new Token(Kind.SEPARATOR, String.valueOf(c), l, col);
                return;
            case '!':
                current = new Token(Kind.REQUIRED, "!", l, col);
                return;
            case '=':
                current = new Token(Kind.IDENTIFYING, "=", l, col);
                return;
            case '~':
                current = new Token(Kind.NOT_IDENTIFYING, "~", l, col);
                return;
            case '#':
                while(position<text.length() && Character.isJavaIdentifierPart(peek(0))) {
                    step();
                }
                current = new Token(Kind.COLOR, text.substring(start, position), l, col);
                if(!current.text.matches("#[0-9A-Fa-f]{6}")) {
                    throw error(current, "'" + current.text + "' is no colour, write it like #F0B2F7");
                }
                return;
            default:
                throw error(new Token(Kind.END, "", l, col), "Unexpected character '" + c + "'");
        }
    }

    private Token expect(final Kind kind, final String what) throws SchemaException {
        if(current.kind != kind) {
            throw error(current, "Expected " + what + " but found " + current.describe());
        }
        final Token token = current;
        advance();
        return token;
    }

    private boolean at(final String keyword) {
        return current.kind==Kind.IDENTIFIER && keyword.equals(current.text);
    }



    /** @param both whether evidence types may be marked, among object types */
    private List<RawType> parseRaw(final boolean both) throws SchemaException {
        advance();
        final List<RawType> raws = new ArrayList<>();
        while(current.kind != Kind.END) {
            final boolean marked = both && at(EVIDENCE_KEYWORD);
            if(marked) {
                advance();
            }
            if(!at(TYPE_KEYWORD)) {
                throw error(current, "Expected '" + TYPE_KEYWORD + "' but found " + current.describe());
            }
            advance();
            final Token typeName = expect(Kind.IDENTIFIER, "a type name");
            final Token color = current.kind==Kind.COLOR ? expect(Kind.COLOR, "a colour") : null;
            final RawType raw = new RawType(marked, typeName, color);
            expect(Kind.OPEN, "'{'");
            while(current.kind==Kind.IDENTIFIER && !at(TYPE_KEYWORD)) {
                final Token valueType = current;
                advance();
                Token mark = null;
                if(current.kind==Kind.REQUIRED || current.kind==Kind.IDENTIFYING
                        || current.kind==Kind.NOT_IDENTIFYING) {
                    mark = current;
                    advance();
                }
                final Token name = expect(Kind.IDENTIFIER, "an attribute name after '" + valueType.text + "'");
                raw.attributes.add(new RawAttribute(valueType, mark, name));
                if(current.kind == Kind.SEPARATOR) {
                    advance();
                }
            }
            if(current.kind != Kind.CLOSE) {
                throw error(current, "Expected an attribute or '}' but found " + current.describe());
            }
            advance();
            raws.add(raw);
        }
        return raws;
    }

    private List<Type> check(final List<RawType> raws) throws SchemaException {
        final Map<String, RawType> byName = new HashMap<>();
        for(final RawType raw : raws) {
            final String name = raw.name.text;
            if(!Schema.isTypeName(name)) {
                throw error(raw.name, "'" + name + "' is reserved and can't name a type");
            }
            if(byName.put(name, raw) != null) {
                throw error(raw.name, "Type '" + name + "' is defined twice");
            }
            if(evidenceTypes && raw.color!=null) {
                throw error(raw.color, "Evidence types have no colour, only object types are boxes in the graph");
            }
        }

        final List<Type> types = new ArrayList<>();
        for(final RawType raw : raws) {
            final Set<String> names = new HashSet<>();
            final List<Attribute> attributes = new ArrayList<>();
            for(final RawAttribute attribute : raw.attributes) {
                final String valueType = attribute.valueType.text;
                final boolean reference = Primitive.of(valueType) == null;
                if(reference) {
                    if(evidenceTypes) {
                        throw error(attribute.valueType, "Unknown value type '" + valueType
                                + "', attributes of evidence types are Text, Number or Date");
                    }
                    if(!byName.containsKey(valueType)) {
                        throw error(attribute.valueType, "Unknown value type '" + valueType
                                + "', use Text, Number, Date or a type of this schema");
                    }
                }
                if(!evidenceTypes && attribute.is(Kind.REQUIRED)) {
                    throw error(attribute.mark, "Attributes of object types can't be required (!):"
                            + " evidence states what it states, only evidence types' attributes can");
                }
                if(evidenceTypes && attribute.mark!=null && !attribute.is(Kind.REQUIRED)) {
                    throw error(attribute.mark, "Attributes of evidence types never identify,"
                            + " only objects are merged: " + attribute.mark.text + " is for those of object types");
                }
                if(reference && attribute.is(Kind.NOT_IDENTIFYING)) {
                    throw error(attribute.mark, "References don't identify anyway:"
                            + " leave out the ~, it's for Text, Number and Date");
                }
                if(!reference && attribute.is(Kind.IDENTIFYING)) {
                    throw error(attribute.mark, "Texts, numbers and dates identify anyway:"
                            + " leave out the =, it's for references");
                }
                final String name = attribute.name.text;
                if(!names.add(name)) {
                    throw error(attribute.name, "Attribute '" + name
                            + "' is defined twice in type '" + raw.name.text + "'");
                }
                attributes.add(new Attribute(name, valueType, attribute.is(Kind.REQUIRED),
                        reference ? attribute.is(Kind.IDENTIFYING) : !attribute.is(Kind.NOT_IDENTIFYING)));
            }
            types.add(new Type(raw.name.text, raw.color!=null ? Color.decode(raw.color.text) : null, attributes));
        }
        return types;
    }
}
