import java.awt.*;
import java.time.LocalDate;
import java.util.List;
import java.util.ArrayList;
import java.util.stream.Collectors;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

/** Desktop client for the in-memory event manager. */
public class Planner extends JPanel {
    private final EventManagement manager = new EventManagement();
    private final List<Event> visible = new ArrayList<>();
    private final JTextField query = new JTextField(12), ceiling = new JTextField(5);
    private final JComboBox<String> venue = new JComboBox<>();
    private final JLabel totals = new JLabel();
    private final DefaultTableModel rows = new DefaultTableModel(
        new String[]{"Date", "Event", "Type", "Venue", "Price", "Seats"}, 0) {
        public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable table = new JTable(rows);
    private final double[] rates = {20, 15, 10, 25};
    private static final String[] TYPES = {"Concert", "Gala", "Screening", "Workshop", "Coming soon"};

    Planner() {
        super(new BorderLayout(0, 18));
        setBorder(BorderFactory.createEmptyBorder(28, 30, 24, 30));
        setBackground(new Color(241, 245, 250));
        JLabel title = new JLabel("Event planner");
        title.setForeground(new Color(25, 48, 82));
        title.setFont(new Font("SansSerif", Font.BOLD, 30));
        JPanel head = new JPanel(new BorderLayout(0, 16));
        head.setOpaque(false);
        head.add(title, BorderLayout.WEST);
        head.add(bar(button("Add event", this::create), button("Group as festival", this::group)), BorderLayout.EAST);
        venue.addItem("All venues");
        for (Location l : Location.values()) venue.addItem(l.name());
        head.add(bar(new JLabel("Search"), query, venue, new JLabel("Max price"), ceiling,
            button("Filter", this::refresh), button("Clear", this::clear)), BorderLayout.SOUTH);
        add(head, BorderLayout.NORTH);
        table.setRowHeight(44);
        table.setShowVerticalLines(false);
        table.setGridColor(new Color(224, 231, 241));
        table.setSelectionBackground(new Color(206, 234, 248));
        table.setSelectionForeground(new Color(12, 53, 84));
        table.getTableHeader().setPreferredSize(new Dimension(0, 36));
        table.getColumnModel().getColumn(1).setPreferredWidth(200);
        table.getColumnModel().getColumn(3).setPreferredWidth(140);
        JScrollPane scroll = new JScrollPane(table);
        scroll.setColumnHeaderView(table.getTableHeader());
        scroll.getViewport().setBackground(Color.WHITE);
        add(scroll, BorderLayout.CENTER);
        totals.setFont(new Font("SansSerif", Font.BOLD, 15));
        JPanel foot = new JPanel(new BorderLayout());
        foot.setOpaque(false);
        foot.add(totals, BorderLayout.WEST);
        foot.add(bar(button("Profit rates", this::margins), button("Manage selected", this::manage)), BorderLayout.EAST);
        add(foot, BorderLayout.SOUTH);
        query.addActionListener(e -> run(this::refresh));
        LocalDate day = LocalDate.now().plusWeeks(2);
        Concert c = manager.addConcertEvent("Midnight Quartet", Location.PlaceDesArts, day, 65, 320, new Artist("Mira"));
        manager.addVIPToConcert(c, new VIP("Alex"));
        manager.addWorkshopEvent("Studio photography", Location.BellCentre, day.plusDays(1), 45, 20);
        manager.addScreeningEvent("City lights", Location.ParcJeanDrapeau, day.plusDays(2), 14, 180, Rating.PG);
        manager.addGalaEvent("Winter benefit", Location.OlympicStadium, day.plusDays(3), 100, 250);
        manager.addComingSoonEvent("Festival announcement", day.plusWeeks(1));
        refresh();
        table.setRowSelectionInterval(0, 0);
    }

    private JPanel bar(Component... items) {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        panel.setOpaque(false);
        for (var item : items) panel.add(item);
        return panel;
    }

    private void run(Runnable action) {
        try { action.run(); }
        catch (RuntimeException ex) { JOptionPane.showMessageDialog(this, ex.getMessage(), "Check entry", JOptionPane.WARNING_MESSAGE); }
    }

    private JButton button(String label, Runnable action) {
        JButton b = new JButton(label);
        b.addActionListener(e -> run(action));
        return b;
    }

    private boolean form(String label, Object... entries) {
        return JOptionPane.showConfirmDialog(this, entries, label, JOptionPane.OK_CANCEL_OPTION,
            JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION;
    }

    private String required(String input) {
        if (input.isBlank()) throw new IllegalArgumentException("Enter a name.");
        return input.trim();
    }

    private double number(String value) {
        double n = Double.parseDouble(value);
        if (!Double.isFinite(n) || n < 0) throw new IllegalArgumentException("Enter a nonnegative number.");
        return n;
    }

    private void clear() {
        query.setText("");
        ceiling.setText("");
        venue.setSelectedIndex(0);
        refresh();
    }

    private void refresh() {
        double max = ceiling.getText().isBlank() ? Double.MAX_VALUE : number(ceiling.getText());
        visible.clear();
        rows.setRowCount(0);
        for (Event e : manager.getHostedEvents()) {
            String loc = e.getLocation().map(Enum::name).orElse("TBD");
            String type = e.getClass().getSimpleName();
            if (!(e.getName()+" "+type).toLowerCase().contains(query.getText().toLowerCase())
                || (venue.getSelectedIndex() > 0 && !loc.equals(venue.getSelectedItem()))
                || (!ceiling.getText().isBlank() && e.getPrice().orElse(Double.POSITIVE_INFINITY) > max)) continue;
            visible.add(e);
            rows.addRow(new Object[]{e.getDate(), e.getName(), type, loc,
                e.getPrice().map(v -> String.format("$%.2f", v)).orElse("—"),
                e.getNumTickets().map(Object::toString).orElse("—")});
        }
        // Festival entries aggregate existing events. Never count their tickets twice.
        FilterResults results = new FilterResults(visible, list -> list.stream()
            .filter(e -> !(e instanceof Festival)).toList());
        totals.setText(String.format("%d events     ·     %d unique VIPs     ·     $%,.2f projected profit",
            visible.size(), manager.calculateNumberOfVIPs(results),
            manager.calculateProfit(results, rates[0], rates[1], rates[2], rates[3])));
    }

    private void create() {
        String type = (String) JOptionPane.showInputDialog(this, "Choose type", "Add event",
            JOptionPane.PLAIN_MESSAGE, null, TYPES, TYPES[0]);
        if (type == null) return;
        var name = new JTextField();
        var date = new JTextField(LocalDate.now().toString());
        var place = new JComboBox<>(Location.values());
        var price = new JTextField("25");
        var seats = new JTextField("100");
        var artist = new JTextField();
        var rating = new JComboBox<>(Rating.values());
        List<Object> fields = new ArrayList<>(List.of("Name", name, "Date (YYYY-MM-DD)", date));
        if (!type.equals("Coming soon")) fields.addAll(List.of("Venue", place, "Ticket price", price, "Capacity", seats));
        if (type.equals("Concert")) fields.addAll(List.of("Artist", artist));
        if (type.equals("Screening")) fields.addAll(List.of("Rating", rating));
        if (!form(type, fields.toArray())) return;
        String n = required(name.getText());
        LocalDate d = LocalDate.parse(date.getText());
        Location l = (Location) place.getSelectedItem();
        if (type.equals("Coming soon")) manager.addComingSoonEvent(n, d);
        else {
            if (l == Location.Multiple || EventFactory.getEvent(l, d) != null)
                throw new IllegalArgumentException("Choose a single, available venue and date.");
            double p = number(price.getText());
            int cap = Integer.parseInt(seats.getText());
            switch (type) {
                case "Concert" -> manager.addConcertEvent(n,l,d,p,cap,new Artist(required(artist.getText())));
                case "Gala" -> manager.addGalaEvent(n,l,d,p,cap);
                case "Workshop" -> manager.addWorkshopEvent(n,l,d,p,cap);
                case "Screening" -> manager.addScreeningEvent(n,l,d,p,cap,(Rating)rating.getSelectedItem());
            }
        }
        clear();
    }

    private void group() {
        List<Event> events = new ArrayList<>();
        for (int row : table.getSelectedRows()) events.add(visible.get(row));
        if (events.size() < 2 || events.stream().anyMatch(e -> e instanceof Festival || e instanceof ComingSoon))
            throw new IllegalArgumentException("Select at least two scheduled events, excluding festivals.");
        double full = events.stream().mapToDouble(e -> e.getPrice().orElse(0.0)).sum();
        String name = JOptionPane.showInputDialog(this, String.format(
            "Separate tickets: $%.2f%nFestival pass (%.0f%% off): $%.2f%nFestival name",
            full, Festival.DISCOUNT * 100, Festival.passPrice(full)));
        if (name != null) {
            manager.addFestivalEvent(required(name), events);
            clear();
        }
    }

    private void margins() {
        JTextField[] fields = new JTextField[4];
        List<Object> items = new ArrayList<>();
        for (int i=0; i<4; i++) {
            fields[i] = new JTextField(String.valueOf(rates[i]));
            items.add(TYPES[i] + " (%)");
            items.add(fields[i]);
        }
        if (!form("Profit rates", items.toArray())) return;
        double[] updated = new double[4];
        for (int i=0; i<4; i++) {
            updated[i] = number(fields[i].getText());
            if (updated[i] > 100) throw new IllegalArgumentException("Enter percentages up to 100.");
        }
        System.arraycopy(updated, 0, rates, 0, 4);
        refresh();
    }

    private void manage() {
        if (table.getSelectedRowCount()!=1) throw new IllegalArgumentException("Select one event.");
        Event e = visible.get(table.getSelectedRow());
        if (e instanceof Concert || e instanceof Gala) {
            List<VIP> guests = e instanceof Concert c ? manager.getVIPsOfConcert(c) : manager.getVIPsOfGala((Gala)e);
            var vip = new JTextField();
            var artist = new JTextField(e instanceof Concert c ? manager.getArtistAtConcert(c).getFullName() : "");
            List<Object> fields = new ArrayList<>();
            if (e instanceof Concert) fields.addAll(List.of("Artist", artist));
            fields.addAll(List.of("Guests", guests.stream().map(VIP::getName).collect(Collectors.joining(", ")), "Add VIP (optional)", vip));
            if (!form(e.getName(), fields.toArray())) return;
            if (e instanceof Concert c) manager.changeArtistAtConcert(c, new Artist(required(artist.getText())));
            if (!vip.getText().isBlank()) {
                VIP guest = new VIP(vip.getText().trim());
                if (e instanceof Concert c) manager.addVIPToConcert(c, guest);
                else manager.addVIPToGala((Gala)e, guest);
            }
        } else if (e instanceof Screening s) {
            var rating = new JComboBox<>(Rating.values());
            rating.setSelectedItem(manager.getScreeningRating(s));
            if (form(e.getName(), "Rating", rating)) manager.changeScreeningRating(s, (Rating)rating.getSelectedItem());
        } else if (e instanceof Workshop w) {
            var others = manager.getHostedEvents().stream().filter(x -> x instanceof Workshop && x!=w).map(x -> (Workshop)x).toList();
            if (others.isEmpty()) throw new IllegalArgumentException("Create another workshop first.");
            var list = new JList<>(others.stream().map(x -> x.getName()+" · "+x.getDate()).toArray(String[]::new));
            var current = manager.getPrerequisiteWorkshops(w);
            for (int i=0; i<others.size(); i++) if (current.contains(others.get(i))) list.addSelectionInterval(i,i);
            if (!form(e.getName(), "Select prerequisites", new JScrollPane(list))) return;
            for (int i=0; i<others.size(); i++) {
                Workshop x = others.get(i);
                if (list.isSelectedIndex(i) && !current.contains(x)) manager.addToPrerequisiteWorkshops(w,x);
                if (!list.isSelectedIndex(i) && current.contains(x)) manager.removeFromPrerequisiteWorkshops(w,x);
            }
        } else if (e instanceof Festival f) {
            double full = f.combinedPrice(), pass = f.getPrice().orElseThrow();
            JOptionPane.showMessageDialog(this, String.format(
                "%s%nSeparate tickets: $%.2f%nDiscount (%.0f%%): $%.2f%nPass price: $%.2f%nAvailable passes: %d",
                f.getName(), full, Festival.DISCOUNT*100, full-pass, pass, f.getNumTickets().orElseThrow()));
        } else JOptionPane.showMessageDialog(this, e.getName()+" · "+e.getDate());
        refresh();
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            Planner planner = new Planner();
            JFrame frame = new JFrame("Event planner");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setContentPane(planner);
            frame.setSize(1100, 620);
            frame.setMinimumSize(new Dimension(960, 470));
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });
    }
}
