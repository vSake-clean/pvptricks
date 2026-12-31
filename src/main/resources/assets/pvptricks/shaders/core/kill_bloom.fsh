#version 330
#extension GL_ARB_separate_shader_objects : require

// Kill effect: kształty rysowane wzorem, bez tekstur. Wynik ma kolor przemnożony przez alfę:
// światło dodaje się do obrazu, płatki go zasłaniają.

layout(location = 0) in vec2 uv;
layout(location = 1) in vec4 tint;
layout(location = 2) flat in ivec2 kind;

layout(location = 0) out vec4 fragColor;

const float TAU = 6.28318531;
const vec3 DEEP = vec3(0.93, 0.33, 0.56);
const vec3 PINK = vec3(1.0, 0.66, 0.82);
const vec3 PALE = vec3(1.0, 0.93, 0.96);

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

vec4 beam() {
    float x = abs(uv.x);
    float h = uv.y * 0.5 + 0.5;
    float v = (exp(-x * x * 9.0) * 0.55 + exp(-x * x * 90.0) * 0.8) * (1.0 - smoothstep(0.8, 1.0, x));
    v *= (1.0 - h) * (1.0 - h) * smoothstep(0.0, 0.03, h) * tint.a;
    return vec4(mix(PINK, PALE, exp(-x * x * 60.0)) * v, min(v, 1.0) * 0.7);
}

void main() {
    if (kind.x == 0) fragColor = petal();
    else if (kind.x == 1) fragColor = spark();
    else if (kind.x == 2) fragColor = flash();
    else if (kind.x == 3) fragColor = flower();
    else fragColor = beam();
}
