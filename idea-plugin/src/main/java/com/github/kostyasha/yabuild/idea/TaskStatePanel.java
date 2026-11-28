package com.github.kostyasha.yabuild.idea;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.intellij.ui.JBSplitter;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.components.JBTabbedPane;
import com.intellij.ui.table.JBTable;
import com.intellij.ui.treeStructure.Tree;
import com.intellij.util.ui.JBUI;

import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreeSelectionModel;
import java.awt.BorderLayout;
import java.awt.event.MouseEvent;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

final class TaskStatePanel {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSSSSSSSS")
            .withZone(ZoneId.systemDefault());

    private record Parameter(String label, JsonElement value) {
        @Override public String toString() { return label; }
    }

    private record Input(String name, String type, JsonElement value) {
        @Override public String toString() { return type == null ? name : name + "  ·  " + type; }
    }

    private TaskStatePanel() {}

    static JComponent inputs(JsonElement values, JsonElement types, JsonElement taskProducts) {
        var root = new DefaultMutableTreeNode();
        if (values != null && values.isJsonObject()) {
            values.getAsJsonObject().entrySet().forEach(entry -> {
                String name = entry.getKey();
                var type = field(types, name);
                root.add(new DefaultMutableTreeNode(new Input(name,
                        type == null || type.isJsonNull() ? null : type.getAsString(), entry.getValue()), false));
            });
        }
        var tree = new Tree(new DefaultTreeModel(root));
        tree.setRootVisible(false);
        tree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
        tree.getEmptyText().setText("No saved inputs");
        var detail = new JPanel(new BorderLayout());
        tree.addTreeSelectionListener(event -> {
            detail.removeAll();
            if (tree.getLastSelectedPathComponent() instanceof DefaultMutableTreeNode node
                    && node.getUserObject() instanceof Input input) {
                var resolution = field(taskProducts, input.name());
                detail.add(resolution != null && resolution.isJsonObject()
                        ? taskProducts(resolution.getAsJsonObject())
                        : valueView(input.name(), input.value()), BorderLayout.CENTER);
            }
            detail.revalidate();
            detail.repaint();
        });
        if (tree.getRowCount() > 0) tree.setSelectionRow(0);
        return split(new JBScrollPane(tree), detail);
    }

    private static JComponent taskProducts(JsonObject resolution) {
        var tabs = new JBTabbedPane();
        tabs.addTab("Tasks", valueView("Tasks", resolution.get("tasks")));
        var model = new FileTableModel();
        model.select(resolution.get("products"));
        var table = fileTable(model);
        var fromProducer = resolution.get("fromProducerState");
        String title = fromProducer != null && fromProducer.getAsBoolean() ? "Latest saved products" : "Products";
        tabs.addTab(title, new JBScrollPane(table));
        return tabs;
    }

    private static JComponent valueView(String title, JsonElement value) {
        var files = new FileTableModel();
        files.select(value);
        if (!files.rows.isEmpty()) {
            if (isProduct(value) || isProductList(value)) return new JBScrollPane(fileTable(files));
            return create(title, value);
        }
        var tree = new Tree(new DefaultTreeModel(parameter(title, value)));
        tree.setShowsRootHandles(true);
        tree.expandRow(0);
        return new JBScrollPane(tree);
    }

    private static JsonElement field(JsonElement object, String name) {
        return object != null && object.isJsonObject() ? object.getAsJsonObject().get(name) : null;
    }

    static JComponent create(String title, JsonElement value) {
        var root = parameter(title, value);
        var tree = new Tree(new DefaultTreeModel(root));
        tree.setShowsRootHandles(true);
        tree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);

        var files = new FileTableModel();
        var table = fileTable(files);
        tree.addTreeSelectionListener(event -> {
            var node = (DefaultMutableTreeNode) tree.getLastSelectedPathComponent();
            files.select(node == null ? null : ((Parameter) node.getUserObject()).value());
        });
        tree.expandRow(0);
        tree.setSelectionRow(0);
        return split(new JBScrollPane(tree), new JBScrollPane(table));
    }

    private static JBTable fileTable(FileTableModel files) {
        var table = new JBTable(files) {
            @Override
            public String getToolTipText(MouseEvent event) {
                int row = rowAtPoint(event.getPoint());
                int column = columnAtPoint(event.getPoint());
                if (row < 0 || column < 0 || convertColumnIndexToModel(column) != 0) return super.getToolTipText(event);
                var product = files.rows.get(convertRowIndexToModel(row));
                return stringValue(product.get("source")) + " → " + stringValue(product.get("destination"))
                        + " · " + product.get("metadata");
            }
        };
        table.getEmptyText().setText("No files in this selection");
        table.setAutoCreateRowSorter(true);
        table.getColumnModel().getColumn(0).setPreferredWidth(JBUI.scale(365));
        table.getColumnModel().getColumn(1).setPreferredWidth(JBUI.scale(225));
        table.getColumnModel().getColumn(2).setPreferredWidth(JBUI.scale(110));
        table.getColumnModel().getColumn(3).setPreferredWidth(JBUI.scale(260));
        table.setDefaultRenderer(Instant.class, new DefaultTableCellRenderer() {
            @Override protected void setValue(Object value) {
                super.setValue(value instanceof Instant time ? DATE.format(time) : "—");
            }
        });
        var sizeRenderer = new DefaultTableCellRenderer() {
            @Override protected void setValue(Object value) {
                super.setValue(value == null ? "—" : value);
            }
        };
        sizeRenderer.setHorizontalAlignment(SwingConstants.RIGHT);
        table.setDefaultRenderer(Long.class, sizeRenderer);

        return table;
    }

    private static JComponent split(JComponent top, JComponent bottom) {
        var pane = new JBSplitter(true, 0.38f);
        pane.setFirstComponent(top);
        pane.setSecondComponent(bottom);
        pane.setPreferredSize(JBUI.size(940, 520));
        return pane;
    }

    private static DefaultMutableTreeNode parameter(String name, JsonElement value) {
        if (value == null || value.isJsonNull()) return leaf(name + " = null", value);
        if (value.isJsonPrimitive()) return leaf(name + " = " + value, value);
        if (isProduct(value)) return leaf(name + " (1 file)", value);
        if (isProductList(value)) {
            int count = value.getAsJsonArray().size();
            return leaf(name + " (" + count + (count == 1 ? " file)" : " files)"), value);
        }

        var node = new DefaultMutableTreeNode(new Parameter(name, value));
        if (value.isJsonObject()) {
            value.getAsJsonObject().entrySet().forEach(entry -> node.add(parameter(entry.getKey(), entry.getValue())));
        } else {
            int index = 0;
            for (JsonElement entry : value.getAsJsonArray()) node.add(parameter("[" + index++ + "]", entry));
        }
        return node;
    }

    private static DefaultMutableTreeNode leaf(String label, JsonElement value) {
        return new DefaultMutableTreeNode(new Parameter(label, value), false);
    }

    private static boolean isProduct(JsonElement value) {
        if (!value.isJsonObject()) return false;
        var object = value.getAsJsonObject();
        return isOptionalString(object, "source") && isOptionalString(object, "destination")
                && isOptionalString(object, "digest") && object.has("metadata");
    }

    private static boolean isProductList(JsonElement value) {
        return value.isJsonArray() && !value.getAsJsonArray().isEmpty()
                && value.getAsJsonArray().asList().stream().allMatch(TaskStatePanel::isProduct);
    }

    private static boolean isOptionalString(JsonObject object, String name) {
        var field = object.get(name);
        return field != null && (field.isJsonNull() || (field.isJsonPrimitive() && field.getAsJsonPrimitive().isString()));
    }

    private static void collectFiles(JsonElement value, List<JsonObject> rows) {
        if (value == null || value.isJsonNull()) return;
        if (isProduct(value)) rows.add(value.getAsJsonObject());
        else if (value.isJsonArray()) value.getAsJsonArray().forEach(entry -> collectFiles(entry, rows));
        else if (value.isJsonObject()) value.getAsJsonObject().entrySet().forEach(entry -> collectFiles(entry.getValue(), rows));
    }

    private static String stringValue(JsonElement value) {
        return value == null || value.isJsonNull() ? "—" : value.getAsString();
    }

    private static final class FileTableModel extends AbstractTableModel {
        private static final List<String> COLUMNS = List.of("File", "mtime", "Size (bytes)", "Checksum");
        private final List<JsonObject> rows = new ArrayList<>();

        void select(JsonElement value) {
            rows.clear();
            collectFiles(value, rows);
            fireTableDataChanged();
        }

        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return COLUMNS.size(); }
        @Override public String getColumnName(int column) { return COLUMNS.get(column); }
        @Override public Class<?> getColumnClass(int column) {
            return switch (column) {
                case 1 -> Instant.class;
                case 2 -> Long.class;
                default -> String.class;
            };
        }

        @Override
        public Object getValueAt(int row, int column) {
            var value = rows.get(row);
            return switch (column) {
                case 0 -> stringValue(value.get("source").isJsonNull() ? value.get("destination") : value.get("source"));
                case 1 -> {
                    var exact = value.get("modifiedAt");
                    if (exact != null && exact.isJsonPrimitive() && exact.getAsJsonPrimitive().isString()) {
                        yield Instant.parse(exact.getAsString());
                    }
                    var mtime = value.get("mtime");
                    if (mtime == null || !mtime.isJsonPrimitive() || !mtime.getAsJsonPrimitive().isNumber()) yield null;
                    double seconds = mtime.getAsDouble();
                    yield Double.isFinite(seconds) ? Instant.ofEpochMilli(Math.round(seconds * 1000)) : null;
                }
                case 2 -> {
                    var size = value.get("size");
                    yield size != null && size.isJsonPrimitive() && size.getAsJsonPrimitive().isNumber()
                            ? size.getAsLong() : null;
                }
                case 3 -> stringValue(value.get("digest"));
                default -> throw new IndexOutOfBoundsException(column);
            };
        }
    }
}
