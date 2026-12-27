import java.time.LocalDate;
import java.util.List;
class CheckPlanner {
    public static void main(String[] args) {
        var m = new EventManagement();
        var d = LocalDate.of(2030,1,1);
        var a = m.addConcertEvent("Concert", Location.BellCentre,d,1,100,new Artist("Mira"));
        var b = m.addGalaEvent("Benefit", Location.PlaceDesArts,d,2,100);
        var c = m.addScreeningEvent("Film", Location.OlympicStadium,d,3,100,Rating.G);
        var w = m.addWorkshopEvent("Class", Location.ParcJeanDrapeau,d,4,100);
        var all = new FilterResults(m.getHostedEvents(), list -> list);
        if (m.calculateProfit(all,1,2,3,4) != 30) throw new AssertionError("Margins");
        m.addVIPToConcert(a,new VIP("Alex"));
        m.addVIPToGala(b,new VIP("Alex"));
        if (m.calculateNumberOfVIPs(all)!=1) throw new AssertionError("Guest count");
        var festival = m.addFestivalEvent("Weekend",List.of(a,b));
        if (festival==null || festival.combinedPrice()!=3 || festival.getPrice().orElseThrow()!=0.60) throw new AssertionError("Festival");
    }
}
