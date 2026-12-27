package ahnung.graph;

import ahnung.graph.GraphCanvas.Edge;
import ahnung.graph.GraphCanvas.Node;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;



public class GraphLayoutTest {

    /** Lays out a tree of boxes, checks that none overlap and returns the room each takes. */
    private static double roomPerBox(final int count, final boolean dense) {
        final List<Node> nodes = new ArrayList<>();
        final List<Edge> edges = new ArrayList<>();
        for(int i=0; i<count; ++i) {
            final Node node = new Node(null);
            node.width = 100 + i%3 * 20;
            node.height = 60;
            node.x = Math.cos(i * 2.4) * 90 * Math.sqrt(i);
            node.y = Math.sin(i * 2.4) * 90 * Math.sqrt(i);
            if(i > 0) {
                edges.add(new Edge(node, nodes.get((i-1) / 3), "father", false));
            }
            nodes.add(node);
        }
        final GraphLayout layout = new GraphLayout();
        layout.setDense(dense);
        for(int step=0; step<400; ++step) {
            layout.step(nodes, edges, 80 * (1 - step/400.0) + 0.5);
        }

        double left = 0, right = 0, top = 0, bottom = 0;
        for(final Node a : nodes) {
            left = Math.min(left, a.x);
            right = Math.max(right, a.x);
            top = Math.min(top, a.y);
            bottom = Math.max(bottom, a.y);
            for(final Node b : nodes) {
                assertTrue(count + " boxes overlap", a==b
                        || Math.abs(a.x - b.x) >= (a.width + b.width) / 2.0
                        || Math.abs(a.y - b.y) >= (a.height + b.height) / 2.0);
            }
        }
        return (right - left) * (bottom - top) / count;
    }

    @Test
    public void denseTakesLessRoom() {
        assertTrue(roomPerBox(60, true) < roomPerBox(60, false) / 2);
    }

    @Test
    public void denseWithoutOverlapsInBigGraphs() {
        roomPerBox(390, true);
        roomPerBox(700, true);
    }
}
