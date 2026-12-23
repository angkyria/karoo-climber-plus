# Road-fixed grade tiles and two climb fields: design

- **Date:** 2026-12-23
- **Status:** approved
- **Size:** small change

## Intent

The next-500 m strip cuts its five tiles from the rider's exact position on every
update. Its numbers and colors keep changing, and about a third of the strip
disagrees with the profile drawn above it. Make each tile a fixed piece of road, so
the strip, the profile and the GRADE field always agree, and add two fields that say
what is left of the climb.

The idea comes from the comparison with RoadAhead, whose blocks are fixed to the road.
No RoadAhead code is used.

## Approaches

| | Trade-off |
|---|---|
| **A. Fixed tiles that scroll with the road (picked by the user)** | Smooth motion, and the rider sees a steep piece coming closer. Tiles at the edges are cut off, so their numbers can't always be shown. |
| B. Fixed tiles that jump every 100 m | Five whole, readable tiles, like Karoo's Climber. Doesn't show how close the next one is. |
| Today: tiles cut from the rider's position | Always "the next 100 m exactly", but unsteady and at odds with the profile. |

## Behavior

### Tiles

- The tiles are the pieces that already color the profile: 100 m each, counted from the
  foot of the climb. The last piece can be 50 to 150 m, as it is today.
- The strip shows the 500 m from the rider to 500 m ahead, and ends at the top. The left
  edge is the rider. The scale is fixed: 100 m is a fifth of the strip.
- Before the climb starts, the strip stands still and shows its first 500 m.
- A number is centered in the visible part of its tile. When that part gets too narrow,
  the number shrinks, to 60% at the smallest, and then disappears. The color stays.
- In practice the tile being ridden loses its number roughly halfway through (`15.1`) or
  after about two thirds (`8.1`). GRADE on the full page always shows it.
- The lighter band on the profile still marks the same 500 m.
- During a reroute there is no elevation: the tiles are still 100 m long and all show the
  climb's average, as today.

### Fields

Both are in the "Climb" group of the full-page field picker, with one decimal and no unit.
The four default fields don't change.

| Field | Shows | During a reroute |
|---|---|---|
| `AVG TO TOP` | Average grade from the rider to the top; before the start, from foot to top | The climb's average |
| `MAX AHEAD` | The highest grade among the tiles still ahead, including the one being ridden | `--` |

`AVG TO TOP` divides the elevation to the top by the climb distance left, not by the
distance to the top, which includes the approach.

`MAX AHEAD` can read lower than the steepest 100 m measured from any point: on 21 real
climbs by 0.7 on average and 2.3 at most. In return it always matches a tile the rider
can see.

## Goals and limits

- Goal: a tile never changes its number or color while it is on screen.
- Goal: strip, profile and GRADE agree at every position.
- Not included: a setting to bring the old tiles back, the taller zoomed views, and any
  change to the elevation history field.
- Battery: the climb panels already redraw on every update, so nothing is drawn more often.

## For the builder

- Put the logic in a pure class under `data/`, tested on the JVM: the 100 m pieces of a
  climb (with and without a profile), the part of each piece inside the strip, and both
  field values. `ClimbOverlayView` only paints it.
- Add the enum entries `AVG_TO_TOP` and `MAX_AHEAD`. Existing names stay, because they
  are saved in settings.
- Tests: a tile's grade stays the same while the rider crosses it; the strip matches the
  profile's pieces; the approach, the last 500 m, the long and short last piece, and a
  climb without a profile; both fields before the start, midway and near the top.
- Compare pictures of the real view before and after, then check on the Karoo in demo mode.
- README: replace the "Smooth next-100 m tiles" and "next-500 m strip" texts, add the
  fields, and renew the screenshots that show the strip.
