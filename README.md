# Event planner

Manage a Montréal event calendar, bundle tickets and estimate profit. The browser interface uses the original Java event manager and runs locally with the JDK alone.

![Calendar and ticket details for a concert](docs/schedule.png)

[Watch the 10-second demo](docs/demo.mp4) · Select a concert and a workshop, create a discounted festival pass, then filter the calendar to see the bundle.

## Run with JDK 17 or newer

From the repository root, run

```sh
javac -d out src/*.java
java -cp out PlannerServer
```

Open [the planner](http://127.0.0.1:5195). Six sample entries load at startup. Open tabs share the calendar until you stop the server. Reloading the page keeps saved edits. Restarting the server restores the examples.

## Try it

1. Select **Midnight Quartet** and **Studio photography** using the checkboxes. **Group as festival** turns $110 in separate tickets into a $22 pass under the original 80% discount. The workshop limits the pass to 20 seats.
2. Select **Light & composition** to add an earlier workshop as a prerequisite. Open a concert to change its artist or invite a VIP. Screening details include the film rating.
3. Combine search, type, venue exclusions and price limits. **Profit rates** changes the percentage of ticket revenue kept by each type. The estimate assumes a full house and counts individual events once. A festival is an alternative ticket package and contributes no extra revenue to that figure.
4. Add a **Coming soon** entry with just a name and a date. Scheduled events require an available venue, price and capacity.

## Design

The [original design decisions](DesignDesisions.pdf) explain the [festival composite](src/Festival.java), [filter decorators](src/FilterTemplate.java) and [visitors](src/Visitor.java) for profit and unique guest totals. The [browser server](src/PlannerServer.java) connects them to the controls. The optional [Swing client](docs/planner.png) runs with `java -cp out Planner`.

Run the margin, guest and festival checks after compilation.

```sh
javac -cp out -d out checks/CheckPlanner.java
java -cp out CheckPlanner
```
