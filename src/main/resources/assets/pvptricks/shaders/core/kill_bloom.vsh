#version 330
#extension GL_ARB_separate_shader_objects : require

// Kill effect: cały ruch płatków, iskier i kwiatu liczony z czasu i losowych liczb w wierzchołkach.

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(std140) uniform KillInfo {
    vec4 Origin; // środek wybuchu względem kamery; w: czas od śmierci (s)
    vec4 Shape;  // x podłoga względem środka (-100: brak), y długość efektu (s), z ziarno 0..1, w styl
};

layout(location = 0) in vec3 Position; // losowe 0..1
layout(location = 1) in vec2 UV0;      // róg kwadratu -1..1
layout(location = 2) in vec4 Color;    // rgb losowe 0..1, a rodzaj

layout(location = 0) out vec2 uv;
layout(location = 1) out vec4 tint;    // rgb światło i barwa, a widoczność
layout(location = 2) flat out ivec2 kind; // x rodzaj, y styl

const float TAU = 6.28318531;
const int PETAL = 0;
const int SPARK = 1;
const int FLASH = 2;
const int FLOWER = 3;
const int BEAM = 4;

const int SAKURA = 0;
const int HOLE = 1;
const int BOLT = 2;
const int ICE = 3;
const int NOVA = 4;

vec3 turn(vec3 v, vec3 axis, float a) {
    float c = cos(a), s = sin(a);
    return v * c + cross(axis, v) * s + axis * dot(axis, v) * (1.0 - c);
}

// Smuga wzdłuż ruchu, bokiem zawsze do kamery.
vec3 streak(vec3 c, vec3 velocity, float len, float wid) {
    vec3 along = normalize(velocity + vec3(0.0001, 0.0002, 0.0001));
    vec3 side = normalize(cross(along, -(Origin.xyz + c)) + vec3(0.00001));
    return c + along * UV0.y * len + side * UV0.x * wid;
}

void main() {
    int style = int(Shape.w + 0.5);
    float t = Origin.w;
    float floorY = Shape.x;
    bool grounded = floorY > -50.0;
    int k = int(Color.a * 5.0 + 0.5);
    vec3 r1 = fract(Position + Shape.z * vec3(7.13, 3.71, 5.97));
    vec3 r2 = fract(Color.rgb + Shape.z * vec3(2.39, 9.17, 4.53));

    // Osie ekranu w świecie, do kwadratów zwróconych do kamery.
    vec3 right = vec3(ModelViewMat[0][0], ModelViewMat[1][0], ModelViewMat[2][0]);
    vec3 up = vec3(ModelViewMat[0][1], ModelViewMat[1][1], ModelViewMat[2][1]);
    vec3 toCamera = normalize(-Origin.xyz + vec3(0.0, 0.0001, 0.0));

    vec3 p = vec3(0.0);
    vec4 light = vec4(1.0);

    if (k == PETAL && style == HOLE) {
        // Szczątki wciągane po spirali: im bliżej, tym szybciej krążą.
        float born = 0.55 * r2.x;
        float fall = mix(1.0, 2.1, r2.y);
        float x = clamp((t - born) / fall, 0.0, 1.0);
        float radius = mix(1.5, 3.6, r1.z) * pow(1.0 - x, 0.62) + 0.02;
        float ang = TAU * r1.x + 1.3 * t + 5.5 * x * x;
        float tilt = 0.32 * (r1.y - 0.5) * radius;
        vec3 c = vec3(cos(ang) * radius, 0.35 + tilt * (1.0 - x), sin(ang) * radius);
        vec3 v = vec3(-sin(ang), 0.0, cos(ang)) - vec3(cos(ang), tilt, sin(ang)) * (0.25 + 1.6 * x);
        float on = smoothstep(0.0, 0.18, t - born) * step(x, 0.999);
        p = streak(c, v, mix(0.07, 0.3, x) * on, mix(0.035, 0.02, x) * on);
        light = vec4(1.0, r2.z, x, on);
    } else if (k == PETAL && style == BOLT) {
        // Iskry z uderzenia: szybko na boki, łukiem w dół.
        float ang = TAU * r1.x;
        float lift = mix(0.05, 1.3, r1.y);
        float speed = mix(3.0, 9.5, r1.z);
        float life = mix(0.35, 1.25, r2.y);
        float reach = (1.0 - exp(-2.2 * t)) / 2.2;
        float start = grounded ? floorY + 0.1 : 0.0;
        vec3 dir = vec3(cos(ang) * cos(lift), sin(lift), sin(ang) * cos(lift));
        vec3 c = dir * speed * reach + vec3(0.0, start - 4.2 * t * t, 0.0);
        vec3 v = dir * speed * exp(-2.2 * t) - vec3(0.0, 8.4 * t, 0.0);
        float on = 1.0 - smoothstep(life * 0.5, life, t);
        if (grounded && c.y < floorY + 0.03) { c.y = floorY + 0.03; v.y = 0.0; }
        p = streak(c, v, (0.05 + 0.02 * length(v)) * on, 0.022 * on);
        light = vec4(1.0, r2.x, 0.0, on * (0.6 + 0.4 * sin(t * 40.0 + ang * 7.0)));
    } else if (k == PETAL && style == NOVA) {
        // Rozżarzone odłamki: część w kuli, część w płaskim pierścieniu.
        float ang = TAU * r1.x;
        bool ring = r2.z < 0.4;
        float lift = ring ? 0.08 * (r1.y - 0.5) : asin(r1.y * 1.6 - 0.6);
        float speed = ring ? mix(8.0, 10.5, r1.z) : mix(2.5, 9.0, r1.z);
        float reach = (1.0 - exp(-2.4 * t)) / 2.4;
        float life = mix(0.9, 2.6, r2.y);
        vec3 dir = vec3(cos(ang) * cos(lift), sin(lift), sin(ang) * cos(lift));
        vec3 c = dir * speed * reach - vec3(0.0, 0.16 * t * t, 0.0);
        if (grounded) c.y = max(c.y, floorY + 0.04);
        float on = 1.0 - smoothstep(life * 0.45, life, t);
        p = streak(c, dir, (0.05 + 0.035 * speed * exp(-2.4 * t)) * on, mix(0.03, 0.055, r2.x) * on);
        light = vec4(1.0, r2.x, clamp(t / life, 0.0, 1.0), on);
    } else if (k == PETAL) {
        // Wybuch hamowany przez powietrze, potem wirujące opadanie.
        float ang = TAU * r1.x;
        float lift = mix(-0.15, 1.25, r1.y);
        float speed = mix(2.4, 7.6, r1.z * r1.z * 0.6 + r2.x * 0.4);
        float drag = 2.7;
        float reach = (1.0 - exp(-drag * t)) / drag;
        vec3 c = vec3(cos(ang) * cos(lift), sin(lift), sin(ang) * cos(lift)) * speed * reach;
        // Lód jest ciężki i spada, płatek szybuje.
        c.y -= style == ICE ? 3.4 * t * t : mix(0.55, 1.05, r2.y) * (t - reach);
        float calm = style == ICE ? 0.0 : smoothstep(0.25, 1.1, t);
        float ph = TAU * r2.z;
        c.xz += calm * 0.2 * vec2(sin(t * 2.3 + ph), cos(t * 1.9 + ph * 1.7));
        c.y += calm * 0.06 * sin(t * 4.1 + ph);
        float swirl = style == ICE ? 0.0 : 0.75 * (1.0 - exp(-1.1 * t));
        c.xz = mat2(cos(swirl), sin(swirl), -sin(swirl), cos(swirl)) * c.xz;

        float rest = floorY + 0.03 + 0.03 * r2.x;
        float above = c.y - rest;
        float lying = grounded ? 1.0 - smoothstep(0.0, 0.3, above) : 0.0;
        if (grounded) c.y = max(c.y, rest);

        // Koziołkowanie w powietrzu, płasko po upadku.
        vec3 axis = normalize(r2.zxy * 2.0 - 1.0 + vec3(0.001, 0.3, 0.002));
        float spin = ph + (2.2 + 4.5 * r1.y) * (style == ICE ? min(t, 0.2 + 0.7 * r1.y) * 2.0 : t + 0.9 * reach);
        vec3 a = turn(vec3(1.0, 0.0, 0.0), axis, spin);
        vec3 b = turn(vec3(0.0, 0.0, 1.0), axis, spin);
        vec3 fa = vec3(cos(ph), 0.0, sin(ph));
        vec3 fb = vec3(-sin(ph), 0.12, cos(ph));
        a = normalize(mix(a, fa, lying));
        b = normalize(mix(b, fb, lying));
        vec3 n = normalize(cross(a, b) + vec3(0.0001));

        float life = mix(0.62, 1.0, r2.y) * Shape.y;
        float size = mix(0.075, 0.135, r1.z) * smoothstep(0.0, 0.1, t) * (1.0 - 0.5 * smoothstep(life - 0.7, life, t));
        p = c + (a * UV0.x * (style == ICE ? 0.5 : 0.82) + b * UV0.y * (style == ICE ? 1.25 : 1.0)) * size;

        // Płatek świeci też od tyłu, więc nigdy nie robi się czarny.
        float sun = abs(dot(n, normalize(vec3(0.35, 0.85, 0.3))));
        float gloss = pow(abs(dot(n, normalize(toCamera + vec3(0.35, 0.85, 0.3)))), 24.0);
        light = vec4(0.86 + 0.16 * sun + 0.22 * gloss, r2.x, 0.0, 1.0 - smoothstep(life - 0.7, life, t));
    } else if (k == SPARK) {
        float ang = TAU * r1.x;
        float born = 0.05 + 0.35 * r2.y;
        float age = t - born;
        float life = mix(0.8, 1.9, r2.x);
        float spin = ang + age * mix(1.2, 2.8, r1.z);
        float ring = mix(0.25, 1.25, r1.y) * (0.35 + 0.65 * (1.0 - exp(-2.2 * max(age, 0.0))));
        p = vec3(cos(spin) * ring, -0.6 + 1.1 * r2.z + age * mix(0.5, 1.3, r1.z), sin(spin) * ring);
        float on = step(0.0, age) * smoothstep(0.0, 0.12, age) * (1.0 - smoothstep(life * 0.5, life, age));
        float twinkle = 0.55 + 0.45 * sin(age * mix(9.0, 16.0, r2.z) + ang);
        // Na tle czarnej dziury białe iskierki tylko by ją psuły.
        float size = style == HOLE ? 0.0 : mix(0.06, 0.15, r2.z) * on * (0.6 + 0.4 * twinkle);
        p += (right * UV0.x + up * UV0.y) * size;
        light = vec4(1.0, r2.x, 0.0, on * twinkle);
    } else if (k == FLASH && style == HOLE) {
        // Sama dziura: wyrasta, wisi i zapada się w punkt.
        float grow = 1.0 - pow(1.0 - clamp(t / 0.45, 0.0, 1.0), 3.0);
        float shut = 1.0 - smoothstep(2.15, 2.5, t);
        float size = 1.75 * grow * shut;
        p = vec3(0.0, 0.35, 0.0) + (right * UV0.x + up * UV0.y) * size;
        light = vec4(grow, t, Shape.z, step(0.001, size));
    } else if (k == FLASH) {
        float x = clamp(t / 0.42, 0.0, 1.0);
        float size = mix(0.5, 2.3, 1.0 - pow(1.0 - x, 3.0)) * step(x, 0.999);
        // Bliżej kamery, żeby nie było widać twardego cięcia o ziemię.
        p = toCamera * min(0.9, 0.4 * length(Origin.xyz)) + (right * UV0.x + up * UV0.y) * size;
        light = vec4(1.0, x, 0.0, (1.0 - x) * (1.0 - x));
    } else if (k == FLOWER) {
        float open = 1.0 - pow(1.0 - clamp(t / 0.75, 0.0, 1.0), 4.0);
        float fade = 1.0 - smoothstep(1.15, 2.3, t);
        float size = 3.0 * step(0.001, fade);
        if (grounded) p = vec3(UV0.x * size, floorY + 0.035, UV0.y * size);
        else p = (right * UV0.x + up * UV0.y) * size * 0.6;
        light = vec4(open, t, Shape.z, fade);
    } else if (style == BOLT) {
        // Piorun: trzy uderzenia, każde innym torem.
        float strike = t < 0.14 ? 0.0 : t < 0.32 ? 1.0 : 2.0;
        float since = t - (strike < 0.5 ? 0.0 : strike < 1.5 ? 0.17 : 0.36);
        float on = step(0.0, since) * exp(-since * (strike < 1.5 ? 9.0 : 6.0)) * step(t, 1.0);
        vec3 side = normalize(cross(vec3(0.0, 1.0, 0.0), toCamera) + vec3(0.0001, 0.0, 0.0));
        float base = grounded ? floorY : -1.0;
        p = side * UV0.x * 1.7 * step(0.01, on) + vec3(0.0, base + (UV0.y * 0.5 + 0.5) * 15.0, 0.0);
        light = vec4(strike, Shape.z, 0.0, on);
    } else if (style == HOLE) {
        // Dżety z biegunów dziury.
        float on = smoothstep(0.3, 0.7, t) * (1.0 - smoothstep(1.9, 2.4, t));
        vec3 side = normalize(cross(vec3(0.0, 1.0, 0.0), toCamera) + vec3(0.0001, 0.0, 0.0));
        p = side * UV0.x * 0.22 * step(0.01, on) + vec3(0.0, 0.35 + UV0.y * 3.6, 0.0);
        light = vec4(1.0, t, 0.0, on);
    } else {
        // Słup światła: szeroki na chwilę, potem cienka nitka, która gaśnie.
        float x = clamp(t / 0.85, 0.0, 1.0);
        vec3 side = normalize(cross(vec3(0.0, 1.0, 0.0), toCamera) + vec3(0.0001, 0.0, 0.0));
        float width = mix(0.55, 0.1, 1.0 - pow(1.0 - x, 3.0)) * step(x, 0.999);
        float base = grounded ? floorY : -1.0;
        p = side * UV0.x * width + vec3(0.0, base + (UV0.y * 0.5 + 0.5) * 6.5, 0.0);
        light = vec4(1.0, x, 0.0, (1.0 - x) * (1.0 - x));
    }

    uv = UV0;
    tint = light;
    kind = ivec2(k, style);
    gl_Position = ProjMat * ModelViewMat * vec4(Origin.xyz + p, 1.0);
}
