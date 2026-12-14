// A thin, generic Android phone frame (no brand, no perspective) drawn in HTML/CSS around
// a real screenshot. Proportions are relative to the screen width so every composition
// uses the same device at any scale.

export const DEVICE = {
    aspect: 2400 / 1080, // screenshot height / width (20:9 Pixel-class capture)
    bezelRatio: 0.022, // bezel / screen width
    screenRadiusRatio: 0.078, // screen corner radius / screen width
    cameraRatio: 0.03, // punch-hole diameter / screen width
    cameraCentreRatio: 0.0146, // punch-hole centre from screen top / screen height
};

/** Outer device size for a given screen width. */
export function deviceSize(screenWidth) {
    const bezel = Math.round(screenWidth * DEVICE.bezelRatio);
    const screenHeight = Math.round(screenWidth * DEVICE.aspect);
    return { width: screenWidth + 2 * bezel, height: screenHeight + 2 * bezel, bezel, screenHeight };
}

/** Screen width that makes the device exactly `height` tall. */
export function screenWidthForHeight(height) {
    return Math.floor(height / (DEVICE.aspect + 2 * DEVICE.bezelRatio));
}

/**
 * @param {object} o
 * @param {string|string[]} o.src screenshot file path, or [left, right] for a centre split
 * @param {number} o.screenWidth
 * @param {object} o.theme marketing theme (frame colours and shadow)
 * @param {string} [o.style] extra inline CSS for positioning
 */
export function device({ src, screenWidth, theme, style = '', alt = '', statusBar }) {
    const { width, height, bezel, screenHeight } = deviceSize(screenWidth);
    const rScreen = Math.round(screenWidth * DEVICE.screenRadiusRatio);
    const rOuter = rScreen + bezel; // concentric
    const cam = Math.round(screenWidth * DEVICE.cameraRatio);
    const camTop = Math.round(screenHeight * DEVICE.cameraCentreRatio - cam / 2);
    const img = (s, clip) => `<img src="file://${s}" alt="${alt}" style="position:absolute;inset:0;width:100%;height:100%;object-fit:cover;object-position:top;${clip ?? ''}">`;
    // Optional status-bar swap: the top `rows` capture pixels come from another real capture
    // with the same demo-mode values and background, so two devices side by side share one
    // status-bar row (see originals/INDEX.md, "Status bar note").
    const bar = statusBar
        ? img(statusBar.src, `clip-path:inset(0 0 ${(100 - (statusBar.rows / 2400) * 100).toFixed(4)}% 0);`)
        : '';
    const screens = (Array.isArray(src)
        ? img(src[0], 'clip-path:inset(0 50% 0 0);') + img(src[1], 'clip-path:inset(0 0 0 50%);')
        : img(src)) + bar;
    const btn = (top, h) => `<div style="position:absolute;right:${-Math.max(2, Math.round(bezel * 0.28))}px;top:${Math.round(height * top)}px;width:${Math.max(3, Math.round(bezel * 0.4))}px;height:${Math.round(height * h)}px;border-radius:2px;background:${theme.frame};"></div>`;
    return `
<div class="device" style="position:absolute;width:${width}px;height:${height}px;${style}">
  ${btn(0.205, 0.07)}${btn(0.31, 0.12)}
  <div style="position:absolute;inset:0;border-radius:${rOuter}px;background:${theme.frame};box-shadow:${theme.shadow}, inset 0 0 0 1px ${theme.frameEdge};"></div>
  <div style="position:absolute;left:${bezel}px;top:${bezel}px;width:${screenWidth}px;height:${screenHeight}px;border-radius:${rScreen}px;overflow:hidden;background:#000;isolation:isolate;">
    ${screens}
    <div style="position:absolute;left:50%;top:${camTop}px;width:${cam}px;height:${cam}px;margin-left:${-cam / 2}px;border-radius:50%;background:#0B0A0A;box-shadow:0 0 0 ${Math.max(1, Math.round(cam * 0.08))}px #1A1717;"></div>
  </div>
</div>`;
}
