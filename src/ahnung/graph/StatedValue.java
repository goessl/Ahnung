package ahnung.graph;

import ahnung.evidence.Page;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;



/**
 * A value of an attribute of an {@link Entity} with the pages stating it.
 */
public final class StatedValue {

    private final String value;
    private final List<Member> members = new ArrayList<>();
    private final List<Page> pages = new ArrayList<>();



    StatedValue(final String value) {
        this.value = value;
    }

    void add(final Member member) {
        members.add(member);
        if(!pages.contains(member.getPage())) {
            pages.add(member.getPage());
        }
    }



    /**
     * @return the value as written in the first evidence stating it
     */
    public String getValue() {
        return value;
    }

    /** @return the objects stating it, maybe written differently, in evidence order */
    public List<Member> getMembers() {
        return Collections.unmodifiableList(members);
    }

    /** @return the pages stating it, in evidence order */
    public List<Page> getPages() {
        return Collections.unmodifiableList(pages);
    }

    @Override
    public String toString() {
        return value;
    }
}
