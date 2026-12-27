package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.gui.ScrollArea;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.GreenhousePlugin;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The orders that wait, each with its button, which can be pressed once the stock holds what it asks for. They come and
 * go while the panel is open, the selected one too: the selection stays on the same order, else at the same place.
 */
public final class OrdersScreen extends GreenhousePanel {
    private static final float ROW = 88, ROWS_TOP = 64;

    private final Consumer<Order> deliver;
    private final Runnable sell;
    private final List<Row> rows = new ArrayList<>();
    private ScrollArea area;
    private Text empty;
    private Button sellStock, close;

    /**
     * @param deliver told the order the player validates, which may be over since
     * @param sell    sells the stock
     */
    public OrdersScreen(GreenhouseLevel level, GreenhouseLook look, Consumer<Order> deliver, Runnable sell) {
        super(level, look, GreenhousePlugin.ORDERS, EDirection.Right, 736, 16, 528, 540);
        this.deliver = deliver;
        this.sell = sell;
    }

    @Override
    protected void launch() {
        text(MARGIN, 12, GreenhouseLook.LARGE, ColorList.White()).setText("Orders");
        empty = text(MARGIN, ROWS_TOP + 8, GreenhouseLook.SMALL, GreenhouseLook.DIMMED);
        area = group().scrollArea().setBounds(left + MARGIN, top + ROWS_TOP, width - 2 * MARGIN,
                GreenhouseLevel.MAX_ORDERS * ROW);
        float below = ROWS_TOP + GreenhouseLevel.MAX_ORDERS * ROW + 8;
        sellStock = group().add(button("", below));
        close = group().add(button("Close", below + BUTTON_HEIGHT + 12));
        refresh();
        if (!selectRow(0))
            group().select(sellStock.isEnabled() ? sellStock : close);
    }

    @Override
    void refresh() {
        if (!isShowing(level.orders()))
            showOrders();
        for (Row row : rows)
            row.refresh();
        empty.setText(rows.isEmpty() ? "None now" : "");
        int value = level.stockValue();
        sellStock.setText(value == 0 ? "Nothing in stock" : "Sell the stock +" + value).setEnabled(value > 0);
    }

    private boolean isShowing(List<Order> orders) {
        if (orders.size() != rows.size())
            return false;
        for (int i = 0; i < rows.size(); ++i) {
            if (rows.get(i).order != orders.get(i))
                return false;
        }
        return true;
    }

    // An area gives each element its place once: all of them again, the buttons after them for Tab
    private void showOrders() {
        GUI selected = group().selected();
        int index = -1;
        Order order = null;
        for (int i = 0; i < rows.size(); ++i) {
            if (rows.get(i).button == selected) {
                index = i;
                order = rows.get(i).order;
            }
        }
        area.clear();
        unloadRows();
        for (Order each : level.orders()) {
            Row row = new Row(each);
            rows.add(row);
            area.add(row.button, (rows.size() - 1) * ROW, ROW, row::placeAt);
            row.refresh();
        }
        for (Button button : new Button[]{sellStock, close}) {
            group().remove(button);
            group().add(button);
        }

        if (index < 0) {
            if (selected != null)
                group().select(selected);
            return;
        }
        int kept = level.orders().indexOf(order);
        if (!selectRow(kept >= 0 ? kept : index))
            group().select(sellStock.isEnabled() ? sellStock : close);
    }

    // This one, else the nearest one before it that can be pressed, else the first one after it
    private boolean selectRow(int wanted) {
        for (int i = Math.min(wanted, rows.size() - 1); i >= 0; --i) {
            if (group().select(rows.get(i).button))
                return true;
        }
        for (int i = wanted + 1; i < rows.size(); ++i) {
            if (group().select(rows.get(i).button))
                return true;
        }
        return false;
    }

    @Override
    protected void update() {
        GUI activated = group().activated();
        if (activated == sellStock)
            sell.run();
        else if (activated == close)
            close();
        else
            deliver(activated);
        super.update();
    }

    private void deliver(GUI activated) {
        for (Row row : rows) {
            if (row.button == activated) {
                deliver.accept(row.order);
                return;
            }
        }
    }

    @Override
    protected void display() {
        super.display();
        for (Row row : rows) {
            if (area.isShown(row.button))
                row.words.display();
        }
    }

    private void unloadRows() {
        for (Row row : rows)
            row.words.unload();
        rows.clear();
    }

    @Override
    protected void unload() {
        super.unload();
        unloadRows();
    }

    /** The buttons of the orders shown, in their order. */
    public List<Button> buttons() {
        List<Button> buttons = new ArrayList<>();
        for (Row row : rows)
            buttons.add(row.button);
        return buttons;
    }

    // The group unloads the button
    private final class Row {
        final Order order;
        final Button button;
        final Text words;

        Row(Order order) {
            this.order = order;
            button = button("Deliver", 0);
            words = GreenhouseLook.text(screenCamera2D(), 0, 0, GreenhouseLook.SMALL, ColorList.White());
        }

        void placeAt(float screenTop) {
            words.setPosition(new Vector2f(left + MARGIN, screenTop + 8));
            button.setPosition(left + MARGIN, screenTop + 36);
        }

        void refresh() {
            words.setText(order.count() + " " + order.seed().label() + ", " + order.pays() + " coins, "
                    + (int) Math.ceil(level.secondsLeft(order)) + " s left, " + level.stock(order.seed())
                    + " in stock");
            button.setEnabled(level.canDeliver(order));
        }
    }
}
