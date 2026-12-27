/**
 * The ink stating a value, marked on the image of its evidence: {@link ahnung.ink.Ink}
 * holds it, the {@link ahnung.ink.InkEditor} marks it, an
 * {@link ahnung.ink.InkLayer} shows it over the image in a
 * {@link ahnung.ink.LayeredImagePanel}.
 * <p>
 * Binarising and the editor's tools come from Paleography: the ink of the
 * {@link ahnung.ink.Selection} (rectangles, ovals, lasso, wand) is detected by
 * a cutoff, two cutoffs or adaptively ({@link ahnung.ink.Thresholder}), of a
 * channel or the distance to picked ink colours; the result is corrected with
 * pen, eraser and by filling or erasing the selection, every change
 * undoable ({@link ahnung.ink.BitmapRecorder}).
 */
package ahnung.ink;
