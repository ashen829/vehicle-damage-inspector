# Labelling guide

For marking damage in CVAT. If this guide does not answer a question, ask; the answer is added here so everyone does the same.

## The task
1. Outline each visible panel.
2. Outline each damage, then set its type, panel and size band.
3. Set the photo's conditions: wet, dirty, night, reflections, blurred.

Label only what you can see in this photo. Do not use another photo to guess, and do not label a face or plate. Report any that is not blurred.

## Panels
Left and right are the car's own, as in the [capture guide](capture-guide.md).

- **One each:** front bumper, grille, bonnet, windscreen, roof, boot or tailgate, rear window, rear bumper
- **Left and right:** front wing, front door, rear door, rear wing, sill, side windows, mirror, headlamp, tail lamp

Wheels, interior and underbody are not labelled in release 1.

## Damage types

| Code | Use for | Not for |
| --- | --- | --- |
| `SCRATCH` | A line or scuff in the paint or plastic surface | Dirt, water marks, panel gaps |
| `DENT` | A change in the panel's shape | Reflections, design lines |
| `CRACK` | A split in a painted or plastic part | Glass or lamps |
| `BROKEN_GLASS` | Any chip, crack or hole in a window or windscreen | Lamps, mirrors |
| `BROKEN_LAMP` | A cracked, holed or shattered lamp | Moisture inside a lamp |
| `MISSING_PART` | A part or piece that is gone | Parts the model never had |

- A dent with a scratch in it gets both labels, each with its own outline.
- A broken mirror glass is `CRACK` on the mirror panel.
- Paint chips and corrosion are release 2. Add the tag `later_type`, with no damage outline.

## Outlines
- Follow the edge of the damage closely. For a thin scratch, draw a narrow shape around the line, not a box.
- Marks less than a hand's width apart that look like one event are one damage. Otherwise, separate them.
- Damage across two panels gets one outline on each panel, joined with a CVAT group.
- For `MISSING_PART`, outline the area where the part should be.

## Size bands
Measure the longest length of the damage against the longest length of its panel, **as seen in the photo**.

| Band | Share of the panel's length |
| --- | --- |
| `SMALL` | Less than 10% |
| `MEDIUM` | 10% to 30% |
| `LARGE` | More than 30% |

Length is used because a long scratch covers almost no area. `MISSING_PART` is always `LARGE`. If the panel is partly out of view, measure in the photo that shows it best. These limits are a first proposal: review them after 200 labelled photos.

## Is it damage?

| Looks like | Clue |
| --- | --- |
| Reflection | It continues across a panel gap, or bends with a design line |
| Dirt or mud | Uneven edge, sits on top of the paint, often low on the car |
| Water | Drops or runs, usually many together |
| Sticker or trim | Clean, regular edge |

If you still cannot tell, outline it and tag it `unsure`. Never guess, and never leave it out silently. `unsure` marks are kept out of training until settled.

## Pairs
Label pickup and return separately first. Then link each return damage to the pickup photos as `NEW`, `PRE_EXISTING`, `WORSENED` or `UNCERTAIN`. If the spot is hidden, reflective or blurred at pickup, it is always `UNCERTAIN`.

## Checking each other
- Two people label every test photo without seeing each other's work.
- They agree when type and panel match and the outlines overlap by at least half (intersection over union of 0.5). For thin scratches, compare position and length instead.
- A third person settles every difference and records why.
- Of the training photos, 1 in 10 is labelled twice. If agreement on finding damage falls below 80%, stop and improve this guide.
- Photos of one vehicle stay together in training or test, never both. Nobody uses test photos to tune a model.
