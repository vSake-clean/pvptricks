#version 330
#extension GL_ARB_separate_shader_objects : require

// Kill effect: kształty rysowane wzorem, bez tekstur. Wynik ma kolor przemnożony przez alfę:
// światło dodaje się do obrazu, płatki go zasłaniają.

layout(location = 0) in vec2 uv;
layout(location = 1) in vec4 tint;
layout(location = 2) flat in ivec2 kind;

layout(location = 0) out vec4 fragColor;

const float TAU = 6.28318531;
// Kolory stylu: głęboki, główny i najjaśniejszy.
vec3 DEEP;
vec3 PINK;
vec3 PALE;

void palette(int style) {
    if (style == 1) { DEEP = vec3(0.34, 0.10, 0.80); PINK = vec3(0.72, 0.42, 1.0); PALE = vec3(1.0, 0.86, 0.70); }
    else if (style == 2) { DEEP = vec3(0.20, 0.42, 1.0); PINK = vec3(0.52, 0.80, 1.0); PALE = vec3(1.0, 1.0, 0.93); }
    else if (style == 3) { DEEP = vec3(0.16, 0.52, 0.86); PINK = vec3(0.56, 0.87, 1.0); PALE = vec3(0.93, 0.99, 1.0); }
    else if (style == 4) { DEEP = vec3(0.88, 0.20, 0.04); PINK = vec3(1.0, 0.58, 0.18); PALE = vec3(1.0, 0.94, 0.74); }
    else { DEEP = vec3(0.93, 0.33, 0.56); PINK = vec3(1.0, 0.66, 0.82); PALE = vec3(1.0, 0.93, 0.96); }
}

// Ziarno przychodzi interpolowane; bez zaokrąglenia szum z ostatnich bitów zmieniałby kształt co piksel.
float whole(float v) {
    return floor(v * 256.0 + 0.5) / 256.0;
}

float hash(float n) {
    return fract(sin(n * 127.1 + 3.7) * 43758.5453);
}

// Łamana z losowych punktów, od -1 do 1.
float zigzag(float x, float seed) {
    float i = floor(x);
    return mix(hash(i + seed * 91.7), hash(i + 1.0 + seed * 91.7), fract(x)) * 2.0 - 1.0;
}

float edge(float d) {
    return smoothstep(0.0, max(fwidth(d) * 1.4, 0.0001), d);
}

// Płatek wiśni: wąska nasada na dole, szeroki koniec z wcięciem.
vec4 petal() {
    float s = uv.y * 0.5 + 0.5;
    float x = uv.x;
    float w = 1.42 * pow(max(s, 0.0001), 0.72) * pow(max(1.0 - s, 0.0001), 0.34);
    float notch = 0.97 - 0.2 * exp(-x * x * 26.0) - s;
    float d = min((w - abs(x)) * 0.8, notch);
    float a = edge(d) * tint.a;
    if (a < 0.004) discard;
    vec3 c = mix(DEEP, PINK, smoothstep(0.0, 0.42, s));
    c = mix(c, PALE, smoothstep(0.35, 0.95, s) * mix(0.55, 0.95, tint.g));
    float vein = exp(-abs(fract((x / max(w, 0.05)) * 3.0 + 0.5) - 0.5) * 26.0) * (1.0 - s) * 0.28;
    c = mix(c, DEEP, vein);
    c *= 0.9 + 0.1 * smoothstep(0.0, 0.18, d);
    return vec4(c * tint.r, 1.0) * a;
}

// Iskra: miękki punkt z czterema promieniami.
vec4 spark() {
    float r = length(uv);
    float core = exp(-r * r * 26.0);
    float rays = exp(-abs(uv.x) * 26.0) * exp(-abs(uv.y) * 3.6) + exp(-abs(uv.y) * 26.0) * exp(-abs(uv.x) * 3.6);
    float v = (core * 1.3 + rays * 0.75 + 0.22 * exp(-r * r * 7.0)) * (1.0 - smoothstep(0.75, 1.0, r)) * tint.a;
    vec3 c = mix(PINK, PALE, clamp(core * 1.6, 0.0, 1.0));
    return vec4(c * v, v * 0.45);
}

vec4 flash() {
    float r = length(uv);
    float g = exp(-r * r * 5.0) * (1.0 - smoothstep(0.7, 1.0, r));
    float v = g * tint.a;
    vec3 c = mix(PINK, vec3(1.0), clamp(g * 1.3 - tint.g, 0.0, 1.0));
    return vec4(c * v, v * 0.8);
}

vec4 flower() {
    float open = tint.r, t = tint.g;
    float r = length(uv) / 0.8;
    float a = atan(uv.y, uv.x) + tint.b * TAU + 0.55 * open;
    float px = max(fwidth(r), 0.0005);
    float R = 0.12 + 0.86 * open;

    // Pięć takich samych płatków: kąt złożony do jednego, dalej ten sam kształt co w petal().
    float f = fract(a / TAU * 5.0) - 0.5;
    float turned = f * TAU / 5.0;
    float along = r * cos(turned) / R;
    float across = abs(r * sin(turned) / R);
    float w = 0.72 * pow(max(along, 0.0001), 0.72) * pow(max(1.0 - along, 0.0001), 0.34);
    float d = min((w - across) * 0.85, 0.97 - 0.13 * exp(-across * across * 95.0) - along) * R;

    float inside = smoothstep(0.0, px * 1.5 + 0.006, d);
    float line = exp(-pow(d / (0.012 + px), 2.0)) + 0.35 * exp(-abs(d) * 18.0);
    float fill = inside * mix(0.62, 0.36, smoothstep(0.0, 1.0, r / max(R, 0.05)));
    // Żyłki od środka i pręciki.
    float veins = inside * (exp(-abs(f) * 60.0 * r) * 0.35 + exp(-abs(abs(f) - 0.13) * 70.0 * r) * 0.18) * smoothstep(0.05, 0.3, r);
    float q = fract(a / TAU * 15.0 + 0.5) - 0.5;
    float stamenR = 0.24 * open;
    float dots = exp(-(pow((r - stamenR) / 0.026, 2.0) + pow(q * r * 5.2 / 0.12, 2.0)));
    float stems = exp(-pow(q * r * 5.2 / 0.05, 2.0)) * step(r, stamenR) * 0.35 * smoothstep(0.02, 0.08, r);
    // Fala, która ucieka na zewnątrz.
    float wave = 1.0 - pow(1.0 - clamp(t / 0.9, 0.0, 1.0), 2.5);
    float ring = exp(-pow((r - 1.18 * wave) / (0.022 + 0.05 * wave), 2.0)) * (1.0 - smoothstep(0.35, 0.9, t));

    float limit = 1.0 - smoothstep(0.92, 1.0, length(uv));
    vec3 c = PINK * (line * 0.95 + ring * 0.8) + mix(DEEP, PINK, 0.45) * fill * 0.95 + DEEP * veins + vec3(1.0, 0.86, 0.55) * (dots + stems);
    // Zasłania ziemię prawie tak mocno, jak świeci, inaczej na jasnej trawie róż robi się beżowy.
    float cover = clamp(line * 0.9 + fill * 1.15 + veins + dots + stems + ring * 0.85, 0.0, 1.0);
    float v = tint.a * limit;
    return vec4(c * v, cover * 0.9 * v);
}

// Rozżarzona smuga: odłamki dziury, pioruna i supernowej. tint.b: jak bardzo wystygła.
vec4 ember() {
    float v = exp(-uv.x * uv.x * 5.0) * (1.0 - smoothstep(0.35, 1.0, abs(uv.y))) * (1.0 - smoothstep(0.7, 1.0, abs(uv.x))) * tint.a;
    vec3 hot = mix(PINK, PALE, exp(-uv.x * uv.x * 16.0) * mix(0.5, 1.0, tint.g));
    vec3 c = kind.y == 1 ? mix(mix(PINK, vec3(1.0, 0.58, 0.26), step(0.55, tint.g)), PALE, tint.b * 0.7) : mix(hot, DEEP, tint.b * 0.85);
    return vec4(c * v, v * 0.75);
}

// Odłamek lodu: sześciokątny kryształ z załamanym światłem.
vec4 shard() {
    vec2 q = abs(uv);
    float d = min(1.0 - q.y - q.x * 0.55, (0.82 - q.x) * 0.8);
    float a = edge(d) * tint.a;
    if (a < 0.004) discard;
    float facet = step(0.0, uv.x + uv.y * 0.35) * 0.5 + step(0.0, uv.x - uv.y * 0.6) * 0.5;
    vec3 c = mix(DEEP, PINK, 0.35 + 0.65 * facet);
    c = mix(c, PALE, max(1.0 - smoothstep(0.0, 0.16, d), 0.55 * facet * tint.g));
    return vec4(c * tint.r, 0.88) * a;
}

// Czarna dziura: cień, pierścień światła i dysk, który z przodu ją zasłania.
vec4 hole() {
    float r = length(uv);
    float t = tint.g;
    vec2 q = mat2(0.94, 0.34, -0.34, 0.94) * uv;
    float shadow = 1.0 - smoothstep(0.25, 0.28, r);
    float photon = exp(-pow((r - 0.285) / 0.014, 2.0)) * 1.2 + 0.5 * exp(-max(r - 0.28, 0.0) * 16.0) * step(0.27, r);

    vec2 e = vec2(q.x, q.y * 3.6);
    float rd = length(e);
    float ang = atan(e.y, e.x);
    float band = smoothstep(0.34, 0.44, rd) * (1.0 - smoothstep(0.55, 0.98, rd));
    float gas = 0.62 + 0.38 * sin(ang * 3.0 + 11.0 * log(rd + 0.05) - t * 7.0) * sin(ang * 5.0 - 7.0 * rd + t * 4.0);
    // Strona lecąca w naszą stronę jest jaśniejsza.
    float disc = band * gas * (1.0 - 0.45 * q.x) * 1.35;
    float front = step(q.y, 0.0);
    // Światło zza dziury zagięte nad nią łukiem.
    float arc = exp(-pow((r - 0.36) / 0.045, 2.0)) * (0.35 + 0.65 * smoothstep(-0.15, 0.3, q.y)) * 0.8;

    float shown = disc * max(front, 1.0 - shadow);
    float glow = (photon + arc) * (1.0 - shadow * 0.85) + 0.28 * exp(-r * r * 7.0) * (1.0 - shadow);
    float limit = 1.0 - smoothstep(0.9, 1.0, r);
    vec3 warm = mix(vec3(1.0, 0.45, 0.16), PALE, clamp(1.15 - rd, 0.0, 1.0));
    vec3 c = warm * shown + mix(PINK, PALE, 0.55) * glow;
    float cover = clamp(max(shadow, shown * 0.9 + glow * 0.6), 0.0, 1.0);
    return vec4(c, cover) * tint.a * limit;
}

// Ziemia pod dziurą: przyciemniony wir.
vec4 swirl() {
    float r = length(uv), t = tint.g;
    float a = atan(uv.y, uv.x);
    float arm = sin(a * 3.0 + 7.5 * log(r + 0.04) + t * 6.5);
    float line = pow(max(arm, 0.0), 5.0) * smoothstep(0.06, 0.25, r);
    float zone = (1.0 - smoothstep(0.35, 0.95, r)) * tint.r * tint.a;
    vec3 c = mix(PINK, DEEP, smoothstep(0.1, 0.8, r)) * line * 0.9;
    return vec4(c, clamp(0.72 - 0.35 * r + 0.3 * line, 0.0, 1.0)) * zone;
}

// Ślad po piorunie: rozgałęzione pęknięcia ze światłem i przypalona ziemia.
vec4 cracks() {
    float r = length(uv), t = tint.g;
    float a = atan(uv.y, uv.x) / TAU + 0.5;
    float v = 0.0;
    for (int i = 0; i < 2; i++) {
        float n = i == 0 ? 7.0 : 11.0;
        float seed = whole(tint.b) * 10.0 + float(i) * 3.0;
        float cell = floor(a * n);
        float f = fract(a * n) - 0.5 + 0.42 * zigzag(r * 9.0, cell + seed) * smoothstep(0.02, 0.2, r);
        float d = abs(f) / n * TAU * r;
        float reach = tint.r * mix(0.45, 0.95, hash(cell * 5.3 + seed));
        float on = 1.0 - smoothstep(reach * 0.7, reach, r);
        v += (exp(-d * 95.0) + 0.3 * exp(-d * 17.0)) * on * (i == 0 ? 1.0 : 0.6);
    }
    float glow = exp(-t * 2.1) * (0.8 + 0.2 * sin(t * 61.0));
    float wave = 1.0 - pow(1.0 - clamp(t / 0.55, 0.0, 1.0), 2.0);
    float ring = exp(-pow((r - wave) / (0.02 + 0.05 * wave), 2.0)) * (1.0 - smoothstep(0.2, 0.55, t));
    float burn = 0.62 * (1.0 - smoothstep(0.12, 0.62, r));
    float limit = (1.0 - smoothstep(0.88, 1.0, r)) * tint.a;
    vec3 c = mix(DEEP, PALE, clamp(v, 0.0, 1.0)) * v * glow * 1.3 + PINK * ring * 0.9;
    // Po zgaśnięciu pęknięcia zostają ciemne.
    return vec4(c, clamp(burn + v * 0.75 + ring * 0.7, 0.0, 1.0)) * limit;
}

float segment(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a, ba = b - a;
    return length(pa - ba * clamp(dot(pa, ba) / dot(ba, ba), 0.0, 1.0));
}

// Płatek śniegu rosnący od środka na oszronionej ziemi.
vec4 snowflake() {
    float r = length(uv), t = tint.g;
    float a = atan(uv.y, uv.x) + tint.b * TAU;
    float sector = TAU / 6.0;
    float f = abs(mod(a, sector) - sector * 0.5);
    vec2 q = r * vec2(cos(f), sin(f));
    float R = 0.9 * tint.r;
    float d = segment(q, vec2(0.0), vec2(R, 0.0));
    for (int i = 1; i <= 4; i++) {
        float x = R * (0.18 + 0.19 * float(i));
        float len = R * (i == 1 ? 0.13 : i == 2 ? 0.24 : i == 3 ? 0.19 : 0.1);
        d = min(d, segment(q, vec2(x, 0.0), vec2(x, 0.0) + len * vec2(0.5, 0.866)));
    }
    // Sześciokąt w środku.
    float hex = abs(q.x * 0.866 + q.y * 0.5 - R * 0.2);
    d = min(d, hex + step(R * 0.3, r));
    float px = max(fwidth(r), 0.0005);
    float line = exp(-pow(d / (0.009 + px), 2.0)) + 0.4 * exp(-d * 26.0);
    float frost = (1.0 - smoothstep(R * 0.35, R * 1.05 + 0.001, r + 0.05 * sin(a * 18.0) + 0.03 * sin(a * 41.0 + 2.0)));
    float wave = 1.0 - pow(1.0 - clamp(t / 0.8, 0.0, 1.0), 2.5);
    float ring = exp(-pow((r - wave) / (0.018 + 0.04 * wave), 2.0)) * (1.0 - smoothstep(0.3, 0.8, t));
    float limit = (1.0 - smoothstep(0.92, 1.0, r)) * tint.a;
    vec3 c = mix(PINK, PALE, clamp(line, 0.0, 1.0)) * line + mix(DEEP, PINK, 0.6) * frost * 0.42 + PINK * ring * 0.8;
    return vec4(c, clamp(line * 0.9 + frost * 0.5 + ring * 0.7, 0.0, 1.0)) * limit;
}

// Supernowa na ziemi: dwie fale, promienie i stygnący żar.
vec4 shock() {
    float r = length(uv), t = tint.g;
    float a = atan(uv.y, uv.x);
    float fast = 1.0 - pow(1.0 - clamp(t / 0.6, 0.0, 1.0), 2.5), slow = 1.0 - pow(1.0 - clamp(t / 1.5, 0.0, 1.0), 2.0);
    float ring = exp(-pow((r - fast) / (0.02 + 0.06 * fast), 2.0)) * (1.0 - smoothstep(0.3, 0.65, t));
    float inner = exp(-pow((r - 0.8 * slow) / 0.03, 2.0)) * (1.0 - smoothstep(0.7, 1.7, t));
    float rough = 0.7 + 0.3 * sin(a * 9.0 + 5.0 * r) * sin(a * 14.0 - 8.0 * r + tint.b * 20.0);
    float rays = pow(max(0.5 + 0.5 * sin(a * 12.0 + tint.b * 30.0 + 2.0 * sin(a * 5.0)), 0.0), 7.0) * exp(-r * 2.6) * (1.0 - smoothstep(0.2, 1.1, t));
    float heat = (1.0 - smoothstep(0.0, 0.75 * slow + 0.05, r)) * rough * exp(-t * 1.5);
    float burn = 0.55 * (1.0 - smoothstep(0.2, 0.8 * slow + 0.21, r));
    float limit = (1.0 - smoothstep(0.92, 1.0, r)) * tint.a;
    vec3 c = PALE * ring + PINK * (inner * 0.9 + rays) + mix(DEEP, PALE, clamp(heat * 1.2, 0.0, 1.0)) * heat * 1.3;
    return vec4(c, clamp(ring * 0.85 + inner * 0.7 + rays * 0.6 + max(heat, burn), 0.0, 1.0)) * limit;
}

// Piorun: łamana linia, która przy ziemi trafia dokładnie w środek, i jedna odnoga.
vec4 bolt() {
    float h = uv.y * 0.5 + 0.5;
    float seed = floor(tint.r + 0.5) * 3.0 + whole(tint.g) * 17.0;
    float way = (0.42 * zigzag(h * 9.0, seed) + 0.13 * zigzag(h * 31.0, seed + 1.0)) * smoothstep(0.0, 0.12, h);
    float fork = mix(way, way + 0.8 * (0.55 - h) * (hash(seed) > 0.5 ? 1.6 : -1.6) + 0.1 * zigzag(h * 27.0, seed + 2.0), step(h, 0.55));
    float d = abs(uv.x - way), e = abs(uv.x - fork);
    float v = exp(-d * 58.0) * 1.5 + 0.42 * exp(-d * 9.0);
    v += (exp(-e * 80.0) * 0.8 + 0.15 * exp(-e * 12.0)) * smoothstep(0.24, 0.34, h) * step(h, 0.55);
    v *= (1.0 - smoothstep(0.72, 1.0, h)) * (1.0 - smoothstep(0.8, 1.0, abs(uv.x))) * tint.a;
    vec3 c = mix(PINK, PALE, clamp(v, 0.0, 1.0));
    return vec4(c * v, min(v, 1.0) * 0.8);
}

vec4 jet() {
    float x = abs(uv.x), h = abs(uv.y);
    float v = (exp(-x * x * 10.0) * 0.45 + exp(-x * x * 90.0) * 0.8) * (1.0 - smoothstep(0.8, 1.0, x));
    v *= smoothstep(0.1, 0.16, h) * (1.0 - h) * (1.0 - h) * (0.8 + 0.2 * sin(h * 24.0 - tint.g * 22.0)) * tint.a;
    return vec4(mix(PINK, PALE, exp(-x * x * 60.0)) * v, min(v, 1.0) * 0.7);
}

vec4 beam() {
    float x = abs(uv.x);
    float h = uv.y * 0.5 + 0.5;
    float v = (exp(-x * x * 9.0) * 0.55 + exp(-x * x * 90.0) * 0.8) * (1.0 - smoothstep(0.8, 1.0, x));
    v *= (1.0 - h) * (1.0 - h) * smoothstep(0.0, 0.03, h) * tint.a;
    return vec4(mix(PINK, PALE, exp(-x * x * 60.0)) * v, min(v, 1.0) * 0.7);
}

void main() {
    int style = kind.y;
    palette(style);
    if (kind.x == 0) fragColor = style == 0 ? petal() : style == 3 ? shard() : ember();
    else if (kind.x == 1) fragColor = spark();
    else if (kind.x == 2) fragColor = style == 1 ? hole() : flash();
    else if (kind.x == 3) fragColor = style == 1 ? swirl() : style == 2 ? cracks() : style == 3 ? snowflake() : style == 4 ? shock() : flower();
    else fragColor = style == 1 ? jet() : style == 2 ? bolt() : beam();
}
