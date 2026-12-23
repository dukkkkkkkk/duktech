// ─────────────────────────────────────────────────────────────
//  JELLY  —  wobbly, gummy, see-through.
//
//  Main menu  : a pastel backdrop with jiggling gummy blobs that
//               squash, stretch, merge and refract the background.
//  Entities / : the silhouette is filled with a wobbling jelly
//  Hands        material (glossy highlights, rim light, bubbles).
//
//  Hackware supplies #version, main(), iResolution and iTime.
// ─────────────────────────────────────────────────────────────

uniform vec3  u_JellyColor;   // main gummy colour        (Color setting)
uniform vec3  u_ShineColor;   // highlight / rim colour   (Color setting)
uniform float u_Wobble;       // how much it jiggles      (0..3)
uniform float u_Shininess;    // specular strength        (0..2)
uniform float u_Opacity;      // see-through-ness         (0..1, entities/hands)
uniform bool  u_Bubbles;      // trapped air bubbles
uniform bool  u_Snow;         // snowflakes falling in front (title screen)

const vec3 LIGHT = vec3(-0.45, 0.65, 0.62);

float jHash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float jNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(jHash(i),                  jHash(i + vec2(1.0, 0.0)), u.x),
               mix(jHash(i + vec2(0.0, 1.0)), jHash(i + vec2(1.0, 1.0)), u.x), u.y);
}

// Bubbles drifting upward; returns (fill, ring) coverage.
vec2 jBubbles(vec2 p, float t) {
    vec2 g = p * 7.0 + vec2(0.0, -t * 0.35);
    vec2 id = floor(g);
    vec2 lp = fract(g) - 0.5;
    float r = jHash(id);
    if (r < 0.72) return vec2(0.0);
    lp += (vec2(jHash(id + 3.1), jHash(id + 7.7)) - 0.5) * 0.45;
    float rad = 0.07 + 0.12 * fract(r * 17.0);
    float d = length(lp);
    float fill = 1.0 - smoothstep(rad - 0.03, rad, d);
    float ring = smoothstep(rad - 0.05, rad - 0.01, d) * fill;
    float glint = 1.0 - smoothstep(0.0, rad * 0.35, length(lp - vec2(-rad, rad) * 0.4));
    return vec2(fill, ring + glint);
}

// Shared gummy shading. n = surface normal, depth = 0 (thin edge) .. 1 (thick core)
vec3 jShade(vec3 n, float depth, vec3 behind, vec2 p, float t) {
    vec3 L = normalize(LIGHT);
    // Thin parts let more light through and look brighter; thick cores go deep.
    vec3 thin  = mix(u_JellyColor, vec3(1.0), 0.35) * 1.15;
    vec3 thick = u_JellyColor * 0.68;
    vec3 body  = mix(thin, thick, depth);

    // Light passing through: tint what's behind.
    vec3 col = mix(behind * u_JellyColor * 1.4, body, 0.55 + 0.35 * depth);

    // Soft wrap diffuse + sub-surface glow.
    float diff = dot(n, L) * 0.5 + 0.5;
    col *= 0.75 + 0.35 * diff;
    col += u_JellyColor * 0.25 * pow(1.0 - depth, 2.0);

    // Glossy highlight + fresnel rim.
    vec3 h = normalize(L + vec3(0.0, 0.0, 1.0));
    float spec = pow(max(dot(n, h), 0.0), 60.0) * 1.6 + pow(max(dot(n, h), 0.0), 8.0) * 0.12;
    float rim  = pow(1.0 - clamp(n.z, 0.0, 1.0), 2.5);
    col += u_ShineColor * (spec * u_Shininess + rim * 0.45);

    if (u_Bubbles) {
        vec2 b = jBubbles(p, t);
        col = mix(col, mix(col, vec3(1.0), 0.25), b.x * 0.6);
        col += u_ShineColor * b.y * 0.55;
    }
    return col;
}

// ── Snow ─────────────────────────────────────────────────────
// One layer of six-armed flakes; several layers at different scales give depth.
float jSnowLayer(vec2 p, float scale, float t, float speed, float seed) {
    vec2 uv = p * scale;
    uv.y += t * speed * scale * 0.18;                         // fall
    uv.x += sin(uv.y * 0.6 + seed * 3.0 + t * 0.4) * 0.35;    // flutter
    uv.x += t * 0.06 * scale;                                 // light wind
    vec2 id = floor(uv);
    vec2 f = fract(uv) - 0.5;
    float r = jHash(id + seed * 17.0);
    if (r < 0.62) return 0.0;
    vec2 d = f - (vec2(jHash(id + 1.7 + seed), jHash(id + 4.3 + seed)) - 0.5) * 0.5;
    float ang = atan(d.y, d.x) + t * (fract(r * 31.0) - 0.5) * 1.5;   // slow spin
    float len = length(d);
    float sz = 0.11 + 0.07 * fract(r * 7.0);
    float arms = pow(abs(cos(ang * 3.0)), 14.0);              // six thin arms
    float star = 1.0 - smoothstep(sz * (0.22 + 0.78 * arms) * 0.75, sz * (0.22 + 0.78 * arms), len);
    float core = 1.0 - smoothstep(sz * 0.18, sz * 0.3, len);
    return max(star, core);
}

float jSnow(vec2 p, float t) {
    return jSnowLayer(p, 14.0, t, 0.5, 0.0) * 0.45
         + jSnowLayer(p, 8.0,  t, 0.8, 1.0) * 0.7
         + jSnowLayer(p, 4.5,  t, 1.2, 2.0);
}

// ── Main menu scene ──────────────────────────────────────────
float jField(vec2 p, float t) {
    float f = 0.0;
    for (int i = 0; i < 7; i++) {
        float fi = float(i);
        vec2 c = vec2(sin(t * 0.31 + fi * 1.7) * 0.95 + sin(t * 0.17 + fi * 4.1) * 0.35,
                      cos(t * 0.23 + fi * 2.3) * 0.42 + sin(t * 0.41 + fi) * 0.08);
        float r = 0.14 + 0.07 * fract(sin(fi * 91.7) * 43758.5);
        float j = sin(t * 5.5 + fi * 2.1) * u_Wobble;        // jiggle
        r *= 1.0 + 0.05 * j;
        vec2 d = p - c;
        d *= vec2(1.0 + 0.07 * j, 1.0 - 0.07 * j);           // squash & stretch
        f += r * r / (dot(d, d) + r * r * 0.35);   // bounded: no hot-spot at the centre
    }
    return f;
}

vec3 jBackdrop(vec2 p, vec2 uv, float t) {
    vec3 top = mix(vec3(1.00, 0.90, 0.96), u_JellyColor, 0.12);
    vec3 bot = mix(vec3(0.86, 0.90, 1.00), u_JellyColor, 0.22);
    vec3 col = mix(bot, top, uv.y);
    // soft polka dots
    vec2 g = p * 6.0 + vec2(t * 0.05, 0.0);
    vec2 lp = fract(g) - 0.5;
    if (mod(floor(g.y), 2.0) > 0.5) lp = fract(g + vec2(0.5, 0.0)) - 0.5;
    col = mix(col, col * 1.06 + 0.02, 1.0 - smoothstep(0.08, 0.1, length(lp)));
    return col;
}

vec4 jMenu(vec2 fragCoord) {
    vec2 res = iResolution.xy;
    vec2 uv = fragCoord / res;
    vec2 p = (fragCoord - 0.5 * res) / res.y;
    float t = iTime;

    // whole-screen gentle wobble
    p += 0.006 * u_Wobble * vec2(sin(p.y * 9.0 + t * 2.0), cos(p.x * 7.0 + t * 1.7));

    float f = jField(p, t);
    float e = 0.0025;
    vec2 grad = vec2(jField(p + vec2(e, 0.0), t) - jField(p - vec2(e, 0.0), t),
                     jField(p + vec2(0.0, e), t) - jField(p - vec2(0.0, e), t)) / (2.0 * e);

    // distance-ish to the blob edge for clean anti-aliasing
    float dist = (f - 1.0) / max(length(grad), 1e-3);
    float px = 1.5 / res.y;
    float inside = clamp(dist / px + 0.5, 0.0, 1.0);

    // drop shadow
    float fs = jField(p - vec2(-0.025, 0.045), t);
    float shadow = smoothstep(0.55, 1.1, fs) * 0.18;

    vec3 bg = jBackdrop(p, uv, t) * (1.0 - shadow);
    float snow = u_Snow ? clamp(jSnow(p, t), 0.0, 1.0) : 0.0;
    if (inside <= 0.0) return vec4(mix(bg, vec3(1.0), snow * 0.95), 1.0);

    float depth = smoothstep(0.0, 2.4, f - 1.0) * 0.85;
    vec3 n = normalize(vec3(-grad * 0.03, 1.0));
    // refraction: look at the backdrop through the jelly
    vec3 behind = jBackdrop(p + n.xy * 0.12, uv + n.xy * 0.12, t);
    vec3 jelly = jShade(n, depth, behind, p, t);
    vec3 col = mix(bg, jelly, inside);
    return vec4(mix(col, vec3(1.0), snow * 0.95), 1.0);
}

// ── Entities / hands material ────────────────────────────────
vec4 jMaterial(vec2 fragCoord) {
    vec2 res = iResolution.xy;
    vec2 p = (fragCoord - 0.5 * res) / res.y;
    float t = iTime;

    float wob = 0.35 + 0.65 * u_Wobble;
    // jiggling surface: two octaves of noise pushed around by a slow wave
    vec2 q = p * 4.0 + vec2(sin(t * 1.3 + p.y * 3.0), cos(t * 1.1 + p.x * 3.0)) * 0.35 * wob;
    float e = 0.03;
    float h  = jNoise(q) * 0.7 + jNoise(q * 2.3 + t * 0.4) * 0.3;
    float hx = jNoise(q + vec2(e, 0.0)) * 0.7 + jNoise((q + vec2(e, 0.0)) * 2.3 + t * 0.4) * 0.3;
    float hy = jNoise(q + vec2(0.0, e)) * 0.7 + jNoise((q + vec2(0.0, e)) * 2.3 + t * 0.4) * 0.3;
    vec3 n = normalize(vec3((h - hx) / e * 0.22 * wob, (h - hy) / e * 0.22 * wob, 1.0));

    float depth = smoothstep(0.15, 0.85, h);
    vec3 behind = mix(u_JellyColor, vec3(1.0), 0.5);
    vec3 jelly = jShade(n, depth, behind, p, t);
    // glossy diagonal streak that slides across, like light on a gummy bear
    float streak = smoothstep(0.08, 0.0, abs(fract((p.x + p.y) * 1.2 - t * 0.15) - 0.5) - 0.02);
    jelly += u_ShineColor * streak * 0.18 * u_Shininess;

    float spark = pow(max(dot(n, normalize(normalize(LIGHT) + vec3(0.0, 0.0, 1.0))), 0.0), 60.0);
    float a = clamp(u_Opacity + spark * 0.4 + streak * 0.1, 0.0, 1.0);
    return vec4(jelly, a);
}

void mainImage(out vec4 fragColor, in vec2 fragCoord) {
#ifdef HW_SURFACE_MAIN_MENU
    fragColor = jMenu(fragCoord);
#else
    fragColor = jMaterial(fragCoord);
#endif
}
