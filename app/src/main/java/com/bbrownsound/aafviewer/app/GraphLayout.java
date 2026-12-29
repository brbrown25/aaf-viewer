package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.core.graph.Graph;
import com.bbrownsound.aafviewer.core.graph.Graph.Edge;
import com.bbrownsound.aafviewer.core.graph.Graph.Node;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javafx.geometry.Point2D;
import javafx.geometry.Rectangle2D;
import org.eclipse.elk.alg.layered.options.LayeredOptions;
import org.eclipse.elk.alg.layered.options.OrderingStrategy;
import org.eclipse.elk.core.RecursiveGraphLayoutEngine;
import org.eclipse.elk.core.math.ElkPadding;
import org.eclipse.elk.core.math.KVector;
import org.eclipse.elk.core.options.Alignment;
import org.eclipse.elk.core.options.CoreOptions;
import org.eclipse.elk.core.options.Direction;
import org.eclipse.elk.core.options.EdgeRouting;
import org.eclipse.elk.core.options.HierarchyHandling;
import org.eclipse.elk.core.options.SizeConstraint;
import org.eclipse.elk.core.util.BasicProgressMonitor;
import org.eclipse.elk.graph.ElkEdge;
import org.eclipse.elk.graph.ElkEdgeSection;
import org.eclipse.elk.graph.ElkNode;
import org.eclipse.elk.graph.util.ElkGraphUtil;

/**
 * Where the boxes and lines of a diagram go. Lines run from left to right as far as possible.
 *
 * @param boxes in drawing order, so a box comes before those inside it
 */
record GraphLayout(List<Box> boxes, List<Line> lines, double width, double height) {

  static final double TITLE = 18;
  static final double SUBTITLE = 15;
  static final double LINE = 15;
  static final double MARGIN = 9;

  /** A box at its place. */
  record Box(Node node, Rectangle2D area) {}

  /** A line, as the points it goes through. */
  record Line(Edge edge, List<Point2D> points) {}

  /** Finds the width that a box needs for its text. */
  interface Measure {
    double width(Node node);
  }

  /** The height of the text of a box. */
  static double textHeight(Node node) {
    return MARGIN
        + TITLE
        + (node.subtitle().isEmpty() ? 0 : SUBTITLE)
        + (node.lines().isEmpty() ? 0 : 4 + node.lines().size() * LINE)
        + MARGIN;
  }

  /** Arranges a diagram. This can take a second or two when there are many boxes. */
  static GraphLayout of(Graph graph, Measure measure) {
    ElkNode root = ElkGraphUtil.createGraph();
    root.setProperty(CoreOptions.ALGORITHM, LayeredOptions.ALGORITHM_ID);
    root.setProperty(CoreOptions.DIRECTION, Direction.RIGHT);
    root.setProperty(CoreOptions.EDGE_ROUTING, EdgeRouting.ORTHOGONAL);
    root.setProperty(CoreOptions.HIERARCHY_HANDLING, HierarchyHandling.INCLUDE_CHILDREN);
    root.setProperty(CoreOptions.SPACING_NODE_NODE, 16.0);
    // Keeps tracks and clips in the order they have in the file.
    root.setProperty(
        LayeredOptions.CONSIDER_MODEL_ORDER_STRATEGY, OrderingStrategy.NODES_AND_EDGES);
    root.setProperty(LayeredOptions.SPACING_NODE_NODE_BETWEEN_LAYERS, 84.0);
    root.setProperty(LayeredOptions.SPACING_EDGE_NODE_BETWEEN_LAYERS, 14.0);

    Map<Object, ElkNode> nodes = new HashMap<>();
    for (Node node : graph.nodes()) {
      ElkNode made = add(root, node, measure, nodes);
      if (!node.children().isEmpty()) {
        double top = textHeight(node) + 6;
        made.setProperty(CoreOptions.PADDING, new ElkPadding(top, 14, 14, 14));
        // Wide enough for its own text, even when what is inside is narrow.
        made.setProperty(
            CoreOptions.NODE_SIZE_CONSTRAINTS, EnumSet.of(SizeConstraint.MINIMUM_SIZE));
        made.setProperty(CoreOptions.NODE_SIZE_MINIMUM, new KVector(measure.width(node), top));
        node.children().forEach(c -> add(made, c, measure, nodes));
      }
    }
    Map<Edge, ElkEdge> edges = new HashMap<>();
    for (Edge edge : graph.edges()) {
      ElkNode from = nodes.get(edge.from());
      ElkNode to = nodes.get(edge.to());
      if (from != null && to != null && from != to) {
        ElkEdge made = ElkGraphUtil.createSimpleEdge(from, to);
        ElkGraphUtil.updateContainment(made);
        edges.put(edge, made);
      }
    }
    new RecursiveGraphLayoutEngine().layout(root, new BasicProgressMonitor());

    List<Box> boxes = new ArrayList<>();
    graph.allNodes().forEach(n -> boxes.add(new Box(n, area(nodes.get(n.key())))));
    List<Line> lines = new ArrayList<>();
    for (Edge edge : graph.edges()) {
      if (edges.containsKey(edge)) {
        lines.add(new Line(edge, points(edges.get(edge))));
      }
    }
    return new GraphLayout(boxes, lines, root.getWidth(), root.getHeight());
  }

  private static ElkNode add(
      ElkNode parent, Node node, Measure measure, Map<Object, ElkNode> nodes) {
    ElkNode made = ElkGraphUtil.createNode(parent);
    made.setProperty(CoreOptions.ALIGNMENT, Alignment.LEFT);
    made.setDimensions(measure.width(node), textHeight(node));
    nodes.put(node.key(), made);
    return made;
  }

  /** ELK gives places inside the box around them, and this adds up the places of those boxes. */
  private static Point2D origin(ElkNode container) {
    double x = 0;
    double y = 0;
    for (ElkNode n = container; n != null; n = n.getParent()) {
      x += n.getX();
      y += n.getY();
    }
    return new Point2D(x, y);
  }

  private static Rectangle2D area(ElkNode node) {
    Point2D at = origin(node);
    return new Rectangle2D(at.getX(), at.getY(), node.getWidth(), node.getHeight());
  }

  private static List<Point2D> points(ElkEdge edge) {
    Point2D at = origin(edge.getContainingNode());
    List<Point2D> points = new ArrayList<>();
    for (ElkEdgeSection section : edge.getSections()) {
      points.add(at.add(section.getStartX(), section.getStartY()));
      section.getBendPoints().forEach(b -> points.add(at.add(b.getX(), b.getY())));
      points.add(at.add(section.getEndX(), section.getEndY()));
    }
    return points;
  }

  /** The place of a box, or null when it is not in the diagram. */
  Box find(Object key) {
    return boxes.stream().filter(b -> b.node().key().equals(key)).findFirst().orElse(null);
  }

  /** The innermost box at a place, or null. */
  Box at(double x, double y) {
    return boxes.reversed().stream().filter(b -> b.area().contains(x, y)).findFirst().orElse(null);
  }
}
