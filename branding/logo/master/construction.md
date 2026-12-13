# Folio mark: construction (v6 final)

Idea (one sentence): one continuous page whose top-right corner is folded down from the page itself, with lines written long, long, short.

## Grid and body (unchanged from v4)
- viewBox 0 0 512 512, mark centred horizontally (margins L/R 84, T/B 41).
- Body box x 84..428, y 41..471 (344 x 430, ratio 0.80).
- Top-left squircle size 84 (handles 52). Bottom corners squircle size 60 (handles 37).

## Fold (revised, v5/v6)
- One continuous silhouette: the top edge runs to T=(276,41), a straight 45 degree diagonal drops to Rr=(428,193), then the right edge continues. Leg 152. Both corners of the diagonal are rounded with a quadratic fillet of 30.
- Solid flap region = the right triangle under the diagonal, right angle at P=(276,193). It is never detached.
- Crease = ONE L-shaped negative-space channel (evenodd hole in `document`), width 14 since v8 (owner asked twice for a finer fold outline; centre-line x=276 down, corner arc radius 44 around (320,149), y=193 across; page-side radius 51, flap-side radius 37, so the curves stay concentric). It stops short of the outer silhouette at both ends: the top end (round cap, top at y=83, 42 of solid above it) and the right end (round cap ends at x=397, 31 from the right edge). The flap stays joined to the body through those two bridges.
- Channel corner is a soft curve: centre-line radius 44, so outer radius 57, inner (flap side) radius 31.
- Flap edge sits at x=289 and y=180. At the tips this meets the silhouette at about (289,55) and (414,180).
- No pie slice, no separate piece. The diagonal is the "paper turning" edge; the curved crease corner gives the softness.

## Lines (unchanged)
Thickness 32, gap 28, caps r16. x 148..364, 148..364, 148..292; y bands 262..294, 322..354, 382..414.

## Small cut (folio-mark-small.svg, for 16-20 px)
Same body and fold geometry, channel width 22 since v8 (top cap y=87, right end x=393), 2 lines thickness 40, gap 36: y 304..344 (x 148..364) and 380..420 (x 148..288).

## Files
- folio-mark.svg: one colour, evenodd; ids `folio-mark > document` (the lines and the crease channel are holes).
- folio-mark-layered.svg: `document` #FF817B (Folio Coral) (silhouette with the crease channel hole), `fold` #FFD0CC (flap region, overlays the document and shares its edge with the channel, so it attaches visually), `lines > line-top, line-middle, line-bottom` #491A19 (dark coral).
- folio-mark-small.svg: small cut (one-colour).
- Iterations v1..v4 (detached leaf versions, rejected), v5 (fold continuous, channel 20, leg 140), v6 (channel 26, leg 152, fillet 30, channel radius 44), v7 (channel 18, small cut 26), v8 (final, by the creative director after owner feedback: channel 14, small cut 22; the layered fold region recomputed by exact quadratic splits of the fillets).

## Evolution vs. Fluent DocumentText
Kept: vertical document, top-right fold, writing lines in the lower half. Changed: proportions and squircle corners; the fold is now a diagonal cut that belongs to the silhouette, with a single curved crease channel that does not sever the flap (Fluent uses a separate flap triangle with a full gap); thicker capsule lines with long/long/short rhythm. No Fluent paths or coordinates were reused or traced.

## Checks and findings
- svg_audit: 100/100, no issues, on all three finals.
- Rendered 512 px and 16/24/32/48/96/192 px (1x plus 4-5x zooms). Main: the fold crease and 3 lines read at 24 px and up; at 16 px the three lines merge (gap about 0.9 px) and the 20-wide crease is faint, so use the small cut at 16-24 px. Since v8 the 14-wide crease is about 0.65 px at 24 px and faint there; the diagonal silhouette still carries the fold. Use the master from 32 px. Small cut: 2 lines and a visible crease at 16 px.
- Layered version checked on #0C1210.

## Adaptive icon fit
Unchanged by the fold change: the extremes are the top-left and bottom-right curves. Enclosing circle about R=249 centred near (256,262) in the 512 space (diameter about 497). Launcher icon (owner asked for more margin to the mask): scale 0.112 on the 108 dp canvas, centred on (260,262), so the enclosing circle is about R28 dp inside the R33 dp safe zone; document about 38.5 x 48 dp. See branding/scripts/build-brand-assets.py.

## Honest risks
- The mark now closely follows the common "document with cut corner" icon shape; distinctiveness rests on proportions, the soft crease corner and the squircle top-left.
- Crease channel is 14 units wide on the 512 canvas (about 0.65 px at 24 px, 0.9 px at 32 px); use the master from 32 px and the small cut below that.
- Fillets are quadratic approximations tuned by eye.
- Tall document inside a circular safe zone ends up fairly small (about 42% of canvas width).
- 512 canvas has about 16% padding; for in-app use a tight viewBox of `84 41 344 430` works.
- No trademark or similarity search beyond a library subject check.
