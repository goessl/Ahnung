package ahnung.evidence;

import ahnung.ink.Ink;
import java.awt.Component;
import java.util.function.BiPredicate;
import java.util.function.Consumer;



/** Edits the ink of a value on the image. */
@FunctionalInterface
interface InkEditing {
    /**
     * @param what whose ink it is, e.g. "birth of #1 Person"
     * @param ink its ink so far, null if none
     * @param confirmation asked before changed ink (null if none) is taken,
     *        with the window it's marked in: if not, marking goes on there
     * @param text receives a reviewed single-line transcription, null for a locked value
     * @param done gets the ink marked (null if none), unless cancelled
     */
    void edit(String what, Ink ink, BiPredicate<Component, Ink> confirmation,
              Consumer<String> text, Consumer<Ink> done);
}
