// ─────────────────────────────────────────────────────────────
//  JELLY sky  —  a candy-pink sky with a wobbling gummy sun and
//  jelly bubbles floating around you. Reads hw_ViewDir.
// ─────────────────────────────────────────────────────────────

uniform vec3  u_JellyColor;
uniform vec3  u_ShineColor;
uniform float u_Wobble;
uniform bool  u_Bubbles;

float jsHash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

void mainImage(out vec4 fragColor, in vec2 fragCoord) {
    vec3 d = normalize(hw_ViewDir);
    float t = iTime;
    const float PI = 3.14159265;

    float lon = atan(d.z, d.x);
    float lat = asin(clamp(d.y, -1.0, 1.0));

    // wobbling horizon line
    float y = d.y + 0.025 * u_Wobble * sin(lon * 3.0 + t * 0.9) * cos(lon * 5.0 - t * 0.6);

    vec3 top     = mix(u_JellyColor, vec3(0.55, 0.62, 1.0), 0.45);
    vec3 horizon = mix(u_JellyColor, vec3(1.0, 0.93, 0.88), 0.72);
    vec3 below   = u_JellyColor * 0.40;
    vec3 col = y > 0.0 ? mix(horizon, top, pow(clamp(y, 0.0, 1.0), 0.55))
                       : mix(horizon, below, pow(clamp(-y, 0.0, 1.0), 0.45));

    // soft jelly bands
    col *= 1.0 + 0.035 * sin(lat * 14.0 + sin(lon * 2.0 + t * 0.5) * 1.5 * u_Wobble);

    // gummy sun
    vec3 sunDir = normalize(vec3(0.35, 0.42, -0.84));
    float ang = acos(clamp(dot(d, sunDir), -1.0, 1.0));
    vec3 side = normalize(cross(sunDir, vec3(0.0, 1.0, 0.0)));
    float a2 = atan(dot(d, cross(side, sunDir)), dot(d, side));
    float sunR = 0.16 * (1.0 + 0.06 * u_Wobble * sin(a2 * 3.0 + t * 3.0) + 0.03 * u_Wobble * sin(t * 6.0));
    float sun = 1.0 - smoothstep(sunR - 0.006, sunR, ang);
    float glow = exp(-ang * 6.0) * 0.45;
    vec3 sunCol = mix(u_JellyColor * 1.25, vec3(1.0), 0.35 + 0.4 * (1.0 - ang / sunR));
    col += u_ShineColor * glow;
    col = mix(col, sunCol, sun);
    // glossy spot on the sun
    float spot = 1.0 - smoothstep(0.0, sunR * 0.35, length(vec2(ang * cos(a2), ang * sin(a2)) - vec2(-0.05, 0.05)));
    col += u_ShineColor * spot * sun * 0.6;

    // floating bubbles
    if (u_Bubbles) {
        float cells = 28.0;
        vec2 g = vec2(lon / (2.0 * PI) * cells, lat / PI * cells * 0.5 - t * 0.04);
        vec2 id = floor(g);
        vec2 lp = fract(g) - 0.5;
        float r = jsHash(id);
        if (r > 0.80) {
            lp.x *= cos(lat);            // undo longitude stretching
            lp += (vec2(jsHash(id + 1.3), jsHash(id + 9.1)) - 0.5) * 0.35;
            float rad = 0.10 + 0.14 * fract(r * 13.0);
            rad *= 1.0 + 0.08 * u_Wobble * sin(t * 4.0 + r * 30.0);
            float dd = length(lp);
            float fill = 1.0 - smoothstep(rad - 0.02, rad, dd);
            float ring = smoothstep(rad - 0.06, rad - 0.01, dd) * fill;
            float glint = 1.0 - smoothstep(0.0, rad * 0.3, length(lp - vec2(-rad, rad) * 0.4));
            float fade = 1.0 - smoothstep(0.75, 0.95, abs(d.y));
            col = mix(col, mix(col, u_JellyColor * 1.2, 0.35), fill * fade);
            col += u_ShineColor * (ring * 0.5 + glint * 0.8) * fade;
        }
    }

    fragColor = vec4(col, 1.0);
}
