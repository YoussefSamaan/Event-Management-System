import com.sun.net.httpserver.*;
import java.io.IOException;
import java.net.*;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;
import static java.nio.charset.StandardCharsets.UTF_8;

/** A single, in-memory workspace bound to the loopback address. */
public final class PlannerServer {
    static final EventManagement manager = new EventManagement();
    static final String[] types = {"Concert", "Gala", "Screening", "Workshop"};
    static final double[] margins = {20, 15, 10, 25};
    static final String origin = "http://127.0.0.1:5195";

    public static void main(String[] args) throws IOException {
        Locale.setDefault(Locale.CANADA);
        LocalDate day = LocalDate.now().plusWeeks(2);
        var concert = manager.addConcertEvent("Midnight Quartet", Location.PlaceDesArts, day, 65, 320, new Artist("Mira Laurent"));
        manager.addVIPToConcert(concert, new VIP("Alex Kim"));
        manager.addVIPToConcert(concert, new VIP("Noah Roy"));
        manager.addWorkshopEvent("Studio photography", Location.BellCentre, day.plusDays(1), 45, 20);
        manager.addScreeningEvent("City Lights", Location.ParcJeanDrapeau, day.plusDays(2), 14, 180, Rating.PG);
        var gala = manager.addGalaEvent("Winter benefit", Location.OlympicStadium, day.plusDays(3), 100, 250);
        manager.addVIPToGala(gala, new VIP("Alex Kim"));
        manager.addWorkshopEvent("Light & composition", Location.BellCentre, day.plusDays(4), 55, 15);
        manager.addComingSoonEvent("Festival announcement", day.plusWeeks(1));
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1",5195), 0);
        server.createContext("/", PlannerServer::handle);
        server.start();
        System.out.println(origin);
    }

    static void handle(HttpExchange x) throws IOException {
        try (x) {
            String path = x.getRequestURI().getPath();
            if (!"127.0.0.1:5195".equals(x.getRequestHeaders().getFirst("Host"))) {
                send(x,403,"text/plain","Local access only");
            } else if (Set.of("/", "/app.js", "/style.css").contains(path)) {
                String type = path.endsWith("css") ? "text/css" : path.endsWith("js") ? "text/javascript" : "text/html";
                send(x,200,type, Files.readString(Path.of("web",path.equals("/")?"index.html":path.substring(1))));
            } else if (path.equals("/schedule") && x.getRequestMethod().equals("POST")
                    && origin.equals(x.getRequestHeaders().getFirst("Origin"))) {
                try {
                    var data = new HashMap<String,String>();
                    byte[] bytes = x.getRequestBody().readNBytes(65537);
                    if (bytes.length > 65536) throw new IllegalArgumentException("Request too large.");
                    for (String pair : new String(bytes, UTF_8).split("&")) {
                        var parts = pair.split("=",2);
                        if (parts.length==2) data.put(parts[0],URLDecoder.decode(parts[1],UTF_8).strip());
                    }
                    var page = schedule(data);
                    send(x,200,"text/html",page);
                } catch (NumberFormatException | DateTimeException | IndexOutOfBoundsException ex) {
                    send(x,400,"text/plain","Check the date, price and seat count.");
                } catch (IllegalArgumentException ex) {
                    send(x,400,"text/plain",ex.getMessage());
                }
            } else send(x,404,"text/plain","Page unavailable");
        }
    }

    static void send(HttpExchange x, int status, String type, String body) throws IOException {
        byte[] content = body.getBytes(UTF_8);
        x.getResponseHeaders().set("Content-Type", type+"; charset=utf-8");
        x.getResponseHeaders().set("Cache-Control","no-store");
        x.getResponseHeaders().set("Content-Security-Policy","default-src 'self'; frame-ancestors 'none'");
        x.sendResponseHeaders(status, content.length);
        x.getResponseBody().write(content);
    }

    static String esc(String s) {
        return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&#39;");
    }
    static String money(double n) { return String.format("$%,.2f",n); }
    static String name(Map<String,String> form, String key) {
        String n = form.getOrDefault(key,"");
        if (n.isBlank() || n.length()>80) throw new IllegalArgumentException("Enter a name of up to 80 characters.");
        return n;
    }
    static double number(String raw) {
        double n = Double.parseDouble(raw);
        if (!Double.isFinite(n) || n<0 || n>10000000) throw new IllegalArgumentException("Amount out of range.");
        return n;
    }
    static String venue(Event e) {
        return e.getLocation().map(l->switch(l) {
            case BellCentre -> "Bell Centre";
            case ParcJeanDrapeau -> "Parc Jean-Drapeau";
            case OlympicStadium -> "Olympic Stadium";
            case PlaceDesArts -> "Place des Arts";
            case Multiple -> "Multiple venues";
        }).orElse("To be announced");
    }
    static List<Event> selection(Map<String,String> form) {
        var all = manager.getHostedEvents();
        return Arrays.stream(form.getOrDefault("ids","").split(",")).filter(s->!s.isBlank())
            .mapToInt(Integer::parseInt).distinct().mapToObj(all::get).toList();
    }

    static void change(Map<String,String> f) {
        var all = manager.getHostedEvents();
        switch (f.getOrDefault("action","")) {
            case "create" -> {
                String n = name(f,"name");
                LocalDate date = LocalDate.parse(f.get("date"));
                String type = f.get("kind");
                if ("ComingSoon".equals(type)) { manager.addComingSoonEvent(n,date); return; }
                Location l = Location.valueOf(f.get("place"));
                if (l == Location.Multiple || EventFactory.getEvent(l,date)!=null)
                    throw new IllegalArgumentException("This venue is already booked on that date.");
                double price = Math.round(number(f.get("price"))*100)/100.0;
                int seats = Integer.parseInt(f.get("seats"));
                if (seats < 1) throw new IllegalArgumentException("Enter at least one seat.");
                switch(type) {
                    case "Concert" -> manager.addConcertEvent(n,l,date,price,seats,new Artist(name(f,"artist")));
                    case "Gala" -> manager.addGalaEvent(n,l,date,price,seats);
                    case "Workshop" -> manager.addWorkshopEvent(n,l,date,price,seats);
                    case "Screening" -> manager.addScreeningEvent(n,l,date,price,seats,Rating.valueOf(f.get("rating")));
                    default -> throw new IllegalArgumentException("Unknown event type.");
                }
            }
            case "bundle" -> {
                var events = selection(f);
                if (events.size()<2 || events.stream().anyMatch(e -> e.getPrice().isEmpty()))
                    throw new IllegalArgumentException("Select at least two priced events.");
                manager.addFestivalEvent(name(f,"name"),events);
            }
            case "rates" -> {
                double[] updated = Arrays.stream(types).mapToDouble(t -> number(f.get(t))).toArray();
                if (Arrays.stream(updated).anyMatch(v->v>100)) throw new IllegalArgumentException("Use 0 to 100 percent.");
                System.arraycopy(updated,0,margins,0,4);
            }
            case "edit" -> {
                Event e = all.get(Integer.parseInt(f.get("id")));
                String guest = f.getOrDefault("guest","");
                if (guest.length()>80) throw new IllegalArgumentException("Use a shorter guest name.");
                if (e instanceof Concert c) {
                    manager.changeArtistAtConcert(c,new Artist(name(f,"artist")));
                    if (!guest.isBlank()) manager.addVIPToConcert(c,new VIP(guest));
                } else if (e instanceof Gala g && !guest.isBlank()) manager.addVIPToGala(g,new VIP(guest));
                else if (e instanceof Screening s) manager.changeScreeningRating(s, Rating.valueOf(f.get("rating")));
                else if (e instanceof Workshop w) {
                    var selected = selection(f);
                    if (selected.stream().anyMatch(x -> !(x instanceof Workshop) || !x.getDate().isBefore(w.getDate())))
                        throw new IllegalArgumentException("Choose earlier workshops.");
                    for (Workshop old : new ArrayList<>(manager.getPrerequisiteWorkshops(w)))
                        manager.removeFromPrerequisiteWorkshops(w,old);
                    for (Event x : selected) manager.addToPrerequisiteWorkshops(w,(Workshop)x);
                }
            }
        }
    }

    static synchronized String schedule(Map<String,String> f) {
        String q = f.getOrDefault("q","").toLowerCase();
        String type = f.getOrDefault("type","");
        String min = f.getOrDefault("min",""), max = f.getOrDefault("max","");
        double low = min.isEmpty()?0:number(min), high = max.isEmpty()?Double.MAX_VALUE:number(max);
        if (low>high) throw new IllegalArgumentException("Minimum price exceeds maximum.");
        Filter filter = new PriceFilter(new EndFilter(),low,high);
        String exclude = f.getOrDefault("exclude","");
        if (!exclude.isEmpty()) filter = new LocationFilter(filter,Location.valueOf(exclude));
        change(f);
        var all = manager.getHostedEvents();
        var visible = new FilterResults(all,filter).getFilteredEvents().stream()
            .filter(e -> type.isEmpty() || e.getClass().getSimpleName().equals(type))
            .filter(e -> (e.getName()+" "+venue(e)).toLowerCase().contains(q))
            .filter(e -> (min.isEmpty() && max.isEmpty()) || e.getPrice().isPresent())
            .sorted(Comparator.comparing(Event::getDate)).toList();
        var singles = new FilterResults(visible, list -> list.stream().filter(e -> !(e instanceof Festival)).toList());
        double profit = manager.calculateProfit(singles,margins[0],margins[1],margins[2],margins[3]);
        StringBuilder html = new StringBuilder("<div class='metrics'>");
        html.append(metric("Scheduled entries",String.valueOf(visible.size())))
            .append(metric("Unique VIPs", String.valueOf(manager.calculateNumberOfVIPs(new FilterResults(visible,new EndFilter())))))
            .append(metric("Projected profit",money(profit))).append("</div><div class='layout'><section class='list'>");
        if (visible.isEmpty()) html.append("<p>No matching events. Try clearing the filters.</p>");
        for (Event e: visible) {
            String kind = e.getClass().getSimpleName();
            String price = e.getPrice().map(PlannerServer::money).orElse("TBD");
            html.append("<div class='entry'>");
            if (e.getPrice().isPresent()) html.append("<input type='checkbox' aria-label='Bundle "+esc(e.getName())+"' value='"+all.indexOf(e)+"' data-price='"+e.getPrice().get()+"'>");
            else html.append("<span></span>");
            html.append("<button class='event' data-id='"+all.indexOf(e)+"'><time>"+e.getDate().format(DateTimeFormatter.ofPattern("MMM'<b>'dd'</b>'"))+"</time>")
                .append("<span><b>"+esc(e.getName())+"</b><small>"+venue(e)+"</small></span>")
                .append("<em class='"+kind+"'>"+(kind.equals("ComingSoon")?"Coming soon":kind)+"</em><b>"+price+"</b></button></div>");
        }
        html.append("</section><aside></aside></div>");
        for (Event e: visible) html.append("<template id='detail"+all.indexOf(e)+"'>"+details(e,all)+"</template>");
        for (int i=0;i<types.length;i++)
            html.append("<input type='hidden' data-rate='"+types[i]+"' value='"+margins[i]+"'>");
        return html.toString();
    }

    static String metric(String title,String value) {
        return "<div><small>"+title+"</small><strong>"+value+"</strong></div>";
    }

    static String details(Event e,List<Event> all) {
        StringBuilder out = new StringBuilder("<small class='eyebrow'>EVENT DETAILS</small><h2>"+esc(e.getName())+"</h2>");
        out.append("<p>"+e.getDate().format(DateTimeFormatter.ofPattern("MMMM d, yyyy"))+"<br>"+venue(e)+"</p>");
        if (e instanceof ComingSoon) return out+"<p>Tickets and venue will be announced later.</p>";
        int capacity = e.getNumTickets().orElseThrow();
        double price = e.getPrice().orElseThrow();
        if (e instanceof Festival festival) {
            double full = festival.combinedPrice();
            out.append(line("Separate tickets",money(full))+line("Discount (80%)",money(full-price)));
            for (Event item:festival.entries()) out.append(line(esc(item.getName()), money(item.getPrice().orElseThrow())));
        }
        out.append(line("Ticket price",money(price))+line("Capacity",String.valueOf(capacity))+line("Sold-out revenue",money(price*capacity)));
        if (e instanceof Festival) return out.toString();
        out.append("<form id='edit'><input type='hidden' name='id' value='"+all.indexOf(e)+"'>");
        if (e instanceof Concert c) out.append("<label>Artist<input name='artist' required value='"+esc(manager.getArtistAtConcert(c).getFullName())+"'></label>");
        if (e instanceof Gala || e instanceof Concert) {
            List<VIP> guests = e instanceof Gala g ? manager.getVIPsOfGala(g) : manager.getVIPsOfConcert((Concert)e);
            out.append("<p>VIPs · "+guests.size()+"</p><div class='guests'>");
            for (VIP guest: guests) out.append("<em>"+esc(guest.getName())+"</em>");
            out.append("</div><label>Add VIP<input name='guest' placeholder='Guest name' maxlength='80'></label>");
        }
        if (e instanceof Screening s) {
            out.append("<label>Film rating<select name='rating'>");
            for (Rating r:Rating.values()) out.append("<option "+(r==manager.getScreeningRating(s)?"selected":"")+">"+r+"</option>");
            out.append("</select></label>");
        }
        if (e instanceof Workshop w) {
            out.append("<p>Prerequisites</p>");
            int count=0;
            for (Event x:all) if (x instanceof Workshop && x.getDate().isBefore(w.getDate())) {
                count++;
                out.append("<label><input type='checkbox' name='required' value='"+all.indexOf(x)+"' "+
                    (manager.getPrerequisiteWorkshops(w).contains(x)?"checked":"")+"> "+esc(x.getName())+"</label>");
            }
            if (count==0) return out+"<small>No earlier workshops available.</small></form>";
        }
        return out+"<button class='primary'>Save changes</button></form>";
    }
    static String line(String text,String value) {
        return "<div class='line'><span>"+text+"</span><b>"+value+"</b></div>";
    }
}
