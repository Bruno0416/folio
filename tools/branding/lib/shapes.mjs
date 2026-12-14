// Parametric Material 3 Expressive shapes, generated as SVG path data on a unit box
// (-1..1 in both axes, centred on 0,0). Every shape is a polygon or star whose corners
// are filleted with true circular arcs, which is how androidx.graphics.shapes builds
// MaterialShapes. The parameters below are tuned by eye to match the M3 shape library.

const TAU = Math.PI * 2;
const fmt = (n) => (Math.abs(n) < 1e-9 ? '0' : n.toFixed(4).replace(/\.?0+$/, ''));

/**
 * Rounds every vertex of a closed polygon with a circular fillet.
 * @param {{x:number,y:number,r:number}[]} pts vertices with fillet radii (unit space)
 */
export function roundedPath(pts) {
    const n = pts.length;
    const corners = pts.map((v, i) => {
        const p = pts[(i - 1 + n) % n];
        const q = pts[(i + 1) % n];
        const a = { x: p.x - v.x, y: p.y - v.y };
        const b = { x: q.x - v.x, y: q.y - v.y };
        const la = Math.hypot(a.x, a.y);
        const lb = Math.hypot(b.x, b.y);
        const ua = { x: a.x / la, y: a.y / la };
        const ub = { x: b.x / lb, y: b.y / lb };
        const cos = Math.min(1, Math.max(-1, ua.x * ub.x + ua.y * ub.y));
        const theta = Math.acos(cos);
        const tanHalf = Math.tan(theta / 2);
        let d = v.r / tanHalf;
        const dMax = Math.min(la, lb) / 2;
        if (d > dMax) d = dMax;
        const r = d * tanHalf;
        const cross = (v.x - p.x) * (q.y - v.y) - (v.y - p.y) * (q.x - v.x);
        return {
            s: { x: v.x + ua.x * d, y: v.y + ua.y * d },
            e: { x: v.x + ub.x * d, y: v.y + ub.y * d },
            r,
            sweep: cross > 0 ? 1 : 0,
        };
    });
    let d = `M${fmt(corners[0].s.x)} ${fmt(corners[0].s.y)}`;
    corners.forEach((c, i) => {
        if (i > 0) d += `L${fmt(c.s.x)} ${fmt(c.s.y)}`;
        d += c.r > 1e-6
            ? `A${fmt(c.r)} ${fmt(c.r)} 0 0 ${c.sweep} ${fmt(c.e.x)} ${fmt(c.e.y)}`
            : `L${fmt(c.e.x)} ${fmt(c.e.y)}`;
    });
    return d + 'Z';
}

/** Regular polygon, first vertex at `startDeg` (0 = right, 90 = down). */
export function polygon(sides, rounding, { startDeg = -90, scaleY = 1 } = {}) {
    const pts = [];
    for (let i = 0; i < sides; i++) {
        const t = (startDeg * Math.PI) / 180 + (i * TAU) / sides;
        pts.push({ x: Math.cos(t), y: Math.sin(t) * scaleY, r: rounding });
    }
    return roundedPath(pts);
}

/** Star with `points` outer vertices; inner radius is a fraction of the outer radius. */
export function star(points, innerRatio, outerRounding, innerRounding, { startDeg = -90 } = {}) {
    const pts = [];
    for (let i = 0; i < points * 2; i++) {
        const t = (startDeg * Math.PI) / 180 + (i * TAU) / (points * 2);
        const outer = i % 2 === 0;
        const rad = outer ? 1 : innerRatio;
        pts.push({ x: Math.cos(t) * rad, y: Math.sin(t) * rad, r: outer ? outerRounding : innerRounding });
    }
    return roundedPath(pts);
}

/** Superellipse (squircle) |x|^n + |y|^n = 1, sampled and closed with short lines. */
export function squircle(exponent = 4, samples = 160) {
    let d = '';
    for (let i = 0; i < samples; i++) {
        const t = (i / samples) * TAU;
        const c = Math.cos(t);
        const s = Math.sin(t);
        const x = Math.sign(c) * Math.abs(c) ** (2 / exponent);
        const y = Math.sign(s) * Math.abs(s) ** (2 / exponent);
        d += `${i === 0 ? 'M' : 'L'}${fmt(x)} ${fmt(y)}`;
    }
    return d + 'Z';
}

/**
 * Smooth closed curve from a polar radius function r(theta) <= 1 (theta 0 = right, y down).
 * Used for scalloped cookies and clovers, whose valleys stay round.
 */
export function polar(radius, samples = 480) {
    let d = '';
    for (let i = 0; i < samples; i++) {
        const t = (i / samples) * TAU;
        const r = radius(t);
        d += `${i === 0 ? 'M' : 'L'}${fmt(Math.cos(t) * r)} ${fmt(Math.sin(t) * r)}`;
    }
    return d + 'Z';
}

/** Scalloped circle with `n` round bumps; `depth` is the valley depth as a radius fraction. */
export const cookie = (n, depth, startDeg = -90) => polar((t) => {
    const phase = n * (t - (startDeg * Math.PI) / 180);
    return 1 - depth * (1 - Math.cos(phase)) / 2;
});

/** Clover with `n` lobes: a cookie whose bumps are widened (flatter lobes, deeper notches). */
export const clover = (n, depth, sharpness = 0.55, startDeg = -90) => polar((t) => {
    const phase = n * (t - (startDeg * Math.PI) / 180);
    const c = (1 + Math.cos(phase)) / 2; // 1 at a lobe, 0 in a notch
    return 1 - depth * (1 - c ** sharpness);
});

/** Horizontal pill (stadium) filling the unit box height `h`. */
export function pill(h = 0.56) {
    const r = h;
    return `M${fmt(-1 + r)} ${fmt(-h)}H${fmt(1 - r)}A${fmt(r)} ${fmt(r)} 0 0 1 ${fmt(1 - r)} ${fmt(h)}H${fmt(-1 + r)}A${fmt(r)} ${fmt(r)} 0 0 1 ${fmt(-1 + r)} ${fmt(-h)}Z`;
}

/** The catalogue used by the templates. Each entry returns path data in the unit box. */
export const SHAPES = {
    // Soft flower, M3 "Sunny": 8 shallow points, generous rounding.
    sunny: () => star(8, 0.82, 0.2, 0.2),
    // M3 "Very sunny": deeper points.
    verySunny: () => star(8, 0.66, 0.16, 0.16),
    // Scalloped circle, M3 "Cookie 9-sided".
    cookie9: () => cookie(9, 0.12),
    // Scalloped circle, M3 "Cookie 6-sided".
    cookie6: () => cookie(6, 0.16),
    // Four rounded lobes, M3 "Clover 4-leaf".
    clover4: () => clover(4, 0.36, 0.5, -45),
    // Eight rounded lobes, M3 "Clover 8-leaf".
    clover8: () => clover(8, 0.2, 0.6),
    // Rounded diamond, M3 "Diamond".
    diamond: () => roundedPath([
        { x: 0, y: -1, r: 0.32 }, { x: 0.86, y: 0, r: 0.32 },
        { x: 0, y: 1, r: 0.32 }, { x: -0.86, y: 0, r: 0.32 },
    ]),
    // Rounded pentagon, M3 "Pentagon".
    pentagon: () => polygon(5, 0.3, { startDeg: -90 }),
    // M3 "Clamshell": flattened octagon with soft corners.
    clamshell: () => roundedPath([
        { x: -0.46, y: -0.82, r: 0.22 }, { x: 0.46, y: -0.82, r: 0.22 },
        { x: 1, y: -0.22, r: 0.22 }, { x: 1, y: 0.22, r: 0.22 },
        { x: 0.46, y: 0.82, r: 0.22 }, { x: -0.46, y: 0.82, r: 0.22 },
        { x: -1, y: 0.22, r: 0.22 }, { x: -1, y: -0.22, r: 0.22 },
    ]),
    // Squircle, exponent 4.
    squircle: () => squircle(4),
    // M3 "Soft burst": 10 points, softened.
    softBurst: () => star(10, 0.78, 0.1, 0.08),
    // M3 "Gem": slanted hexagon.
    gem: () => roundedPath([
        { x: -0.36, y: -0.96, r: 0.24 }, { x: 0.5, y: -0.86, r: 0.24 },
        { x: 0.98, y: -0.06, r: 0.24 }, { x: 0.4, y: 0.94, r: 0.24 },
        { x: -0.5, y: 0.86, r: 0.24 }, { x: -0.98, y: 0.04, r: 0.24 },
    ]),
    // M3 "Arch": a rounded rectangle with a semicircular top.
    arch: () => 'M-0.86 0A0.86 0.86 0 0 1 0.86 0V0.72A0.28 0.28 0 0 1 0.58 1H-0.58A0.28 0.28 0 0 1 -0.86 0.72Z',
    // Horizontal pill.
    pill: () => pill(0.56),
    // Circle.
    circle: () => 'M-1 0A1 1 0 0 1 1 0A1 1 0 0 1 -1 0Z',
};

/**
 * Returns an SVG <path> for a named shape placed in a box.
 * @param {string} name key of SHAPES
 * @param {{x:number,y:number,size:number,fill:string,rotate?:number,opacity?:number}} o
 */
export function shapeSvg(name, { x = 0, y = 0, size, fill, rotate = 0, opacity = 1 }) {
    const d = SHAPES[name]();
    const s = size / 2;
    return `<path d="${d}" fill="${fill}"${opacity < 1 ? ` fill-opacity="${opacity}"` : ''} transform="translate(${x + s} ${y + s}) rotate(${rotate}) scale(${s})"/>`;
}

/** Standalone SVG for one shape, for the shape sheet and the README. */
export function shapeDocument(name, size, fill) {
    return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${size} ${size}" width="${size}" height="${size}">${shapeSvg(name, { size, fill })}</svg>`;
}
