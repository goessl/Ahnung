package ahnung.evidence;

import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Collectors;



/**
 * Which evidence the evidence list shows: all, those of an evidence type,
 * or those without type. Documents pass with one of their pages too, but their
 * pages needn't have a type.
 */
public final class EvidenceFilter implements Predicate<Evidence> {

    private enum Kind {
        ALL, OF_TYPE, WITHOUT_TYPE
    }



    private final Kind kind;
    private final String type;

    private EvidenceFilter(final Kind kind, final String type) {
        this.kind = kind;
        this.type = type;
    }



    public static EvidenceFilter all() {
        return new EvidenceFilter(Kind.ALL, null);
    }

    public static EvidenceFilter ofType(final String type) throws NullPointerException {
        return new EvidenceFilter(Kind.OF_TYPE, Objects.requireNonNull(type));
    }

    public static EvidenceFilter withoutType() {
        return new EvidenceFilter(Kind.WITHOUT_TYPE, null);
    }



    /** @return whether all evidence passes */
    public boolean isAll() {
        return kind == Kind.ALL;
    }

    /** @return whether the evidence or one of its pages passes */
    @Override
    public boolean test(final Evidence evidence) {
        switch(kind) {
            case OF_TYPE:
                return evidence.getParts().stream().anyMatch(this::testPart);
            case WITHOUT_TYPE:
                return evidence.getType() == null; //pages needn't have one
            case ALL:
            default:
                return true;
        }
    }

    private boolean testPart(final Evidence part) {
        return type.equals(part.getType());
    }

    /**
     * @param document a document passing the filter
     * @return the pages that pass themselves, null if it's only about the document
     */
    public List<Page> getPages(final Document document) {
        if(kind != Kind.OF_TYPE) {
            return null;
        }
        final List<Page> pages = document.getPages().stream().filter(this::testPart).collect(Collectors.toList());
        return pages.isEmpty() ? null : pages;
    }



    @Override
    public int hashCode() {
        return Objects.hash(kind, type);
    }

    @Override
    public boolean equals(final Object obj) {
        if(this == obj) {
            return true;
        }
        if(obj==null || getClass()!=obj.getClass()) {
            return false;
        }
        final EvidenceFilter other = (EvidenceFilter)obj;
        return kind==other.kind && Objects.equals(type, other.type);
    }

    @Override
    public String toString() {
        switch(kind) {
            case OF_TYPE:
                return type;
            case WITHOUT_TYPE:
                return "Without type";
            case ALL:
            default:
                return "All evidence";
        }
    }
}
