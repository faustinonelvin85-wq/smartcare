package com.smartcare.ui.components;

import com.smartcare.ui.theme.Theme;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.RowSorter;
import javax.swing.SortOrder;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.border.MatteBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableRowSorter;

/**
 * Read-only table with the same look as the appointment schedule (46 px rows, zebra stripes,
 * small-caps header with sort arrow, coloured "pill" cells from {@link Theme}). Used by the
 * Patients, Visit History and Settings pages.
 */
public class DataTable extends JTable {

    private static final long serialVersionUID = 1L;

    private final DefaultTableModel model;
    private String emptyTitle = "Nothing to show";
    private String emptyHint = "";

    /**
     * @param columns   column titles
     * @param widths    preferred widths (same length as columns)
     */
    public DataTable(String[] columns, int[] widths) {
        this(new DefaultTableModel(columns, 0) {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        }, widths);
    }

    private DataTable(DefaultTableModel model, int[] widths) {
        super(model);
        this.model = model;
        setRowHeight(46);
        setShowGrid(false);
        setIntercellSpacing(new Dimension(0, 0));
        setFillsViewportHeight(true);
        setBackground(Color.WHITE);
        setSelectionBackground(Theme.ROW_SELECTED);
        setSelectionForeground(Theme.INK);
        setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        setRowSorter(new TableRowSorter<>(model));
        for (int i = 0; i < widths.length && i < getColumnCount(); i++) {
            getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
        setDefaultRenderer(Object.class, new TextCell());
        getTableHeader().setReorderingAllowed(false);
        getTableHeader().setPreferredSize(new Dimension(0, 40));
        getTableHeader().setDefaultRenderer(new HeaderCell());
    }

    /** Shows column {@code col} as a pill coloured by {@code colors} (fg, bg). */
    public DataTable pillColumn(int col, Function<String, Color[]> colors) {
        getColumnModel().getColumn(col).setCellRenderer(new PillCell(colors));
        return this;
    }

    /** Text shown when the table has no rows. */
    public DataTable emptyState(String title, String hint) {
        this.emptyTitle = title;
        this.emptyHint = hint == null ? "" : hint;
        return this;
    }

    /** Replaces all rows. */
    public void setRows(List<Object[]> rows) {
        String selected = selectedKey();
        model.setRowCount(0);
        for (Object[] r : rows) {
            model.addRow(r);
        }
        if (selected != null) {
            for (int i = 0; i < getRowCount(); i++) {
                if (selected.equals(String.valueOf(getValueAt(i, 0)))) {
                    setRowSelectionInterval(i, i);
                    break;
                }
            }
        }
    }

    /** Value of the first column of the selected row (usually the record ID), or null. */
    public String selectedKey() {
        int row = getSelectedRow();
        return row < 0 ? null : String.valueOf(getValueAt(row, 0));
    }

    /** The table inside a scroll pane with the rounded border used by the schedule. */
    public JScrollPane inScrollPane() {
        JScrollPane scroll = new JScrollPane(this);
        UiFactory.thinScroll(scroll);
        scroll.setBorder(new CompoundBorder(new LineBorder(Theme.BORDER, 1, true), new EmptyBorder(1, 1, 1, 1)));
        scroll.getViewport().setBackground(Color.WHITE);
        return scroll;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (getRowCount() == 0) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setFont(Theme.font(Font.BOLD, 15));
            FontMetrics fm = g2.getFontMetrics();
            int y = getHeight() / 2 - 6;
            g2.setColor(Theme.INK);
            g2.drawString(emptyTitle, (getWidth() - fm.stringWidth(emptyTitle)) / 2, y);
            g2.setFont(Theme.font(Font.PLAIN, 12));
            fm = g2.getFontMetrics();
            g2.setColor(Theme.MUTED);
            g2.drawString(emptyHint, (getWidth() - fm.stringWidth(emptyHint)) / 2, y + 22);
            g2.dispose();
        }
    }

    private static Color rowColor(boolean selected, int row) {
        return selected ? Theme.ROW_SELECTED : (row % 2 == 0 ? Color.WHITE : Theme.ROW_ALT);
    }

    /** Plain text cells; first column muted, second bold (same as the schedule). */
    private static final class TextCell extends DefaultTableCellRenderer {
        private static final long serialVersionUID = 1L;

        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean focus, int row, int col) {
            super.getTableCellRendererComponent(t, v, false, false, row, col);
            setBorder(new EmptyBorder(0, 12, 0, 4));
            setBackground(rowColor(sel, row));
            setToolTipText(v == null ? null : String.valueOf(v));
            int model = t.convertColumnIndexToModel(col);
            if (model == 0) {
                setForeground(Theme.MUTED);
                setFont(Theme.font(Font.PLAIN, 12));
            } else if (model == 1) {
                setForeground(Theme.INK);
                setFont(Theme.font(Font.BOLD, 13));
            } else {
                setForeground(Theme.LABEL);
                setFont(Theme.font(Font.PLAIN, 12));
            }
            return this;
        }
    }

    /** Rounded coloured label. */
    private static final class PillCell extends JPanel implements TableCellRenderer {
        private static final long serialVersionUID = 1L;
        private final transient Function<String, Color[]> colors;
        private String text = "";
        private Color fg = Theme.INK;
        private Color bg = Color.WHITE;
        private Color rowBg = Color.WHITE;

        PillCell(Function<String, Color[]> colors) {
            this.colors = colors;
            setOpaque(false);
        }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean focus, int row, int col) {
            text = v == null ? "" : String.valueOf(v);
            Color[] c = colors.apply(text);
            fg = c[0];
            bg = c[1];
            rowBg = rowColor(sel, row);
            return this;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setColor(rowBg);
            g2.fillRect(0, 0, getWidth(), getHeight());
            if (!text.isEmpty()) {
                g2.setFont(Theme.font(Font.BOLD, 11));
                FontMetrics fm = g2.getFontMetrics();
                int pw = Math.min(fm.stringWidth(text) + 24, getWidth() - 14);
                int ph = 24;
                int py = (getHeight() - ph) / 2;
                g2.setColor(bg);
                g2.fillRoundRect(12, py, pw, ph, ph, ph);
                g2.setColor(fg);
                g2.drawString(text, 12 + (pw - fm.stringWidth(text)) / 2, py + (ph + fm.getAscent() - fm.getDescent()) / 2);
            }
            g2.dispose();
        }
    }

    /** Light header with small caps labels and a sort arrow. */
    private static final class HeaderCell extends DefaultTableCellRenderer {
        private static final long serialVersionUID = 1L;

        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean focus, int row, int col) {
            super.getTableCellRendererComponent(t, v, false, false, row, col);
            String label = String.valueOf(v).toUpperCase(Locale.ROOT);
            List<? extends RowSorter.SortKey> keys = t.getRowSorter() == null ? List.of() : t.getRowSorter().getSortKeys();
            if (!keys.isEmpty() && keys.get(0).getColumn() == t.convertColumnIndexToModel(col)
                    && keys.get(0).getSortOrder() != SortOrder.UNSORTED) {
                label += keys.get(0).getSortOrder() == SortOrder.ASCENDING ? "  ▲" : "  ▼";
            }
            setText(label);
            setFont(Theme.font(Font.BOLD, 11));
            setForeground(Theme.MUTED);
            setBackground(Theme.HEADER_BG);
            setOpaque(true);
            setBorder(new CompoundBorder(new MatteBorder(0, 0, 1, 0, Theme.BORDER), new EmptyBorder(0, 12, 0, 4)));
            return this;
        }
    }
}
