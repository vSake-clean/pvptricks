#version 330
#extension GL_ARB_separate_shader_objects : require

// Kosmiczne niebo Shake Client: gwiazdy, Droga Mleczna, mgławice, planeta, księżyc, zorza i meteory,
// czarna dziura w Endzie i tło menu. Wynik ma kolor przemnożony przez alfę: alfa 0 dodaje światło
// do nieba gry, planeta i księżyc (alfa 1) je zasłaniają. End i tło menu są nieprzezroczyste.

uniform sampler2D Sampler0; // Droga Mleczna: R poświata, G pył, B i A mgławice (zapisane jako pierwiastek)
uniform sampler2D Sampler1; // powtarzalny szum

layout(std140) uniform CosmicInfo {
    mat4 StarRot;      // świat -> układ gwiazd
    vec4 Params;       // x czas (s), y noc 0..1, z migotanie, w tekstury gotowe 0..1
    vec4 Params2;      // x przesunięcie zorzy, y obrót planety, z mgławice, w Droga Mleczna
    vec4 Toggles;      // x planeta, y zorza, z tryb (0 niebo, 1 End, 2 tło menu), w: 1 góry i horyzont, 0 sam kosmos
    vec4 SunDir;       // w układzie gwiazd
    vec4 MoonDir;      // w układzie gwiazd; w: promień kątowy (0 = bez księżyca)
    vec4 MoonInfo;     // x kąt fazy, y widoczność, z dzień 0..1
    vec4 GalCenter;
    vec4 GalNormal;
    vec4 PlanetDir;    // w: promień kątowy
    vec4 PlanetAxis;
    vec4 HoleDir;      // świat; w: odległość kamery w promieniach horyzontu
    vec4 HoleDisk;     // normalna dysku akrecyjnego
    vec4 FlashDir;     // błysk Endu; w: jasność
    vec4 Accent0;
    vec4 Accent1;
    vec4 Accent2;
    vec4 Meteors[18];  // 6 x (start, droga), (kierunek, ogon), (jasność, szerokość)
};

layout(location = 0) in vec3 worldPos;

layout(location = 0) out vec4 fragColor;

const float PI = 3.14159265;
const float TAU = 6.28318531;
const float MW_LAT = 0.73303829; // CosmicBake.MW_LAT
const float HOLE_IN = 3.0;       // wewnętrzna krawędź dysku (ostatnia stabilna orbita)
const float HOLE_OUT = 11.0;

uvec3 pcg3d(uvec3 v) {
    v = v * 1664525u + 1013904223u;
    v.x += v.y * v.z;
    v.y += v.z * v.x;
    v.z += v.x * v.y;
    v ^= v >> 16u;
    v.x += v.y * v.z;
    v.y += v.z * v.x;
    v.z += v.x * v.y;
    return v;
}

vec3 rand3(uvec3 v) {
    return vec3(pcg3d(v)) * (1.0 / 4294967296.0);
}

// Kierunek -> ściana sześcianu i współrzędne na niej, wyrównane tak, by komórki miały podobny kąt.
void cubeFace(vec3 d, out int axis, out float sgn, out vec2 w) {
    vec3 a = abs(d);
    vec2 uv;
    if (a.x >= a.y && a.x >= a.z) {
        axis = 0;
        sgn = d.x > 0.0 ? 1.0 : -1.0;
        uv = d.yz / a.x;
    } else if (a.y >= a.z) {
        axis = 1;
        sgn = d.y > 0.0 ? 1.0 : -1.0;
        uv = d.xz / a.y;
    } else {
        axis = 2;
        sgn = d.z > 0.0 ? 1.0 : -1.0;
        uv = d.xy / a.z;
    }
    w = atan(uv) * (4.0 / PI);
}

vec3 faceDir(int axis, float sgn, vec2 w) {
    vec2 uv = tan(w * (PI / 4.0));
    if (axis == 0) return normalize(vec3(sgn, uv));
    if (axis == 1) return normalize(vec3(uv.x, sgn, uv.y));
    return normalize(vec3(uv, sgn));
}

vec3 starColor(float k) {
    vec3 hot = vec3(0.62, 0.74, 1.0);
    vec3 mid = vec3(1.0, 0.96, 0.90);
    vec3 cool = vec3(1.0, 0.68, 0.42);
    return k < 0.55 ? mix(hot, mid, smoothstep(0.0, 0.55, k)) : mix(mid, cool, smoothstep(0.55, 1.0, k));
}

// Jedna warstwa gwiazd: w każdej komórce siatki co najwyżej jedna gwiazda.
vec3 starLayer(vec3 d, int axis, float sgn, vec2 w, float cells, float density, float fluxMin, float fluxMax, uint seed,
               float px, float night, float low, float halo, float margin) {
    vec2 g = (w * 0.5 + 0.5) * cells;
    vec2 cell = floor(g);
    uint face = uint(axis * 2 + (sgn > 0.0 ? 1 : 0)) + seed * 8u;
    vec3 r = rand3(uvec3(uvec2(cell), face));
    if (r.x >= density) return vec3(0.0);
    vec3 r2 = rand3(uvec3(uvec2(cell) + 7919u, face + 3u));
    vec2 f0 = margin + (1.0 - 2.0 * margin) * r.yz;
    vec3 s = faceDir(axis, sgn, (cell + f0) / cells * 2.0 - 1.0);
    float dist = length(d - s);
    float reach = margin / cells * (PI * 0.5);
    if (dist > reach) return vec3(0.0);

    // Rozkład potęgowy: dużo słabych, mało jasnych.
    float flux = min(fluxMin * pow(max(r.x / density, 0.0005), -0.62), fluxMax);
    // O zmierzchu gwiazdy wychodzą po kolei, najpierw najjaśniejsze.
    float sky = 1.0 - night;
    flux *= smoothstep(0.5, 1.3, flux / max(sky * 2.4, 0.0001));
    // Migotanie, mocniejsze nisko nad horyzontem.
    float t = Params.x;
    float tw = 0.6 * sin(t * (1.6 + 3.2 * r2.x) + r2.y * TAU) + 0.4 * sin(t * (5.1 + 4.0 * r2.y) + r2.x * TAU);
    flux *= max(1.0 + Params.z * mix(0.22, 0.7, low) * tw, 0.0);

    float sigma = px * (0.5 + 0.16 * sqrt(flux));
    float core = exp(-dist * dist / (2.0 * sigma * sigma));
    vec3 col = starColor(r2.z);
    vec3 c = mix(col, vec3(1.0), clamp(flux * core * 0.4, 0.0, 0.65)) * flux * core;
    if (halo > 0.0) {
        float hs = min(halo * sqrt(flux), reach * 0.28);
        float win = 1.0 - smoothstep(reach * 0.5, reach, dist);
        c += col * flux * (0.05 * exp(-dist * dist / (2.0 * hs * hs)) + 0.018 * exp(-dist / (hs * 0.8))) * win;
    }
    return c;
}

// Droga Mleczna, mgławice i gwiazdy w kierunku sd (układ gwiazd).
vec3 deepSpace(vec3 sd, float px, float night, float low, float extDiffuse, float extStars) {
    vec3 gE = cross(GalNormal.xyz, GalCenter.xyz);
    float lon = atan(dot(sd, gE), dot(sd, GalCenter.xyz));
    float lat = asin(clamp(dot(sd, GalNormal.xyz), -1.0, 1.0));
    vec4 mw = vec4(0.0);
    if (abs(lat) < MW_LAT) {
        mw = texture(Sampler0, vec2(lon / TAU + 0.5, lat / MW_LAT * 0.5 + 0.5));
        mw *= mw * Params.w;
    }
    float nebOn = Params2.z;
    float bulge = exp(-lon * lon / 0.4) * exp(-lat * lat / 0.06);
    vec3 tint = mix(vec3(0.56, 0.67, 1.0), vec3(1.0, 0.82, 0.6), clamp(bulge * 1.4, 0.0, 1.0));
    vec3 milky = tint * mw.r * 2.0 * (1.0 - 0.94 * mw.g);
    milky *= mix(vec3(1.0), vec3(1.0, 0.72, 0.54), clamp(mw.g * 1.5, 0.0, 1.0) * 0.5);
    vec3 space = milky * 0.42 * Params2.w * night * night * night;
    vec3 neb = Accent0.rgb * mw.b * 0.36 + Accent1.rgb * mw.a * 0.24 + Accent2.rgb * (mw.b * mw.a) * 0.32
            + vec3(1.0, 0.94, 0.97) * mw.b * mw.b * mw.b * 0.06;
    space += neb * (1.0 - 0.8 * mw.g) * nebOn * pow(night, 2.5);
    space *= extDiffuse;

    // Gwiazdy: trzy warstwy, gęściej w Drodze Mlecznej i w mgławicach.
    int axis;
    float sgn;
    vec2 w;
    cubeFace(sd, axis, sgn, w);
    float boost = 1.0 + (6.0 * mw.r * Params2.w + 1.8 * (mw.b + mw.a) * nebOn) * (1.0 - mw.g);
    vec3 stars = starLayer(sd, axis, sgn, w, 220.0, 0.022 * boost, 0.05, 0.6, 1u, px, night, low, 0.0, 0.25)
            + starLayer(sd, axis, sgn, w, 96.0, 0.045 * min(boost, 2.5), 0.2, 1.4, 2u, px, night, low, 0.0, 0.25)
            + starLayer(sd, axis, sgn, w, 34.0, 0.06, 0.7, 4.0, 3u, px, night, low, 0.0028, 0.3);
    stars *= 1.0 - 0.75 * mw.g;
    return space + stars * extStars * smoothstep(0.0, 0.2, night);
}

float ringDensity(float rr) {
    if (rr < 1.3 || rr > 2.4) return 0.0;
    float edge = smoothstep(1.3, 1.38, rr) * (1.0 - smoothstep(2.22, 2.4, rr));
    float fine = texture(Sampler1, vec2(rr * 0.23, 0.37)).b;
    float coarse = texture(Sampler1, vec2(rr * 0.08, 0.71)).g;
    float d = edge * (0.55 + 0.45 * fine) * (0.45 + 0.75 * coarse) * mix(1.0, 0.55, smoothstep(2.0, 2.35, rr));
    float gap = (rr - 1.95) / 0.04;
    d *= 1.0 - 0.9 * exp(-gap * gap);
    return clamp(d, 0.0, 1.0);
}

// Gazowy olbrzym z pierścieniami, oświetlony przez słońce (fazy jak u prawdziwej planety).
vec4 planet(vec3 d, float px, out vec3 glow) {
    glow = vec3(0.0);
    vec3 C = PlanetDir.xyz;
    float rad = PlanetDir.w;
    float cd = dot(d, C);
    if (cd < cos(rad * 2.9)) return vec4(0.0);
    vec3 A = PlanetAxis.xyz;
    vec3 L = SunDir.xyz;
    float rho = sin(rad);
    float chord = length(d - C);
    float cover = clamp((rad - chord) / px + 0.5, 0.0, 1.0);

    vec4 body = vec4(0.0);
    float tHit = 1.0e9;
    if (cover > 0.0) {
        float disc = max(cd * cd - (1.0 - rho * rho), 0.0);
        tHit = cd - sqrt(disc);
        vec3 hit = d * tHit;
        vec3 n = normalize(hit - C);
        float mu = clamp(dot(n, -d), 0.0, 1.0);
        float lit = smoothstep(-0.1, 0.4, dot(n, L));

        vec3 e1 = normalize(cross(A, abs(A.y) < 0.9 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0)));
        vec3 e2 = cross(A, e1);
        float plat = dot(n, A);
        float plon = atan(dot(n, e2), dot(n, e1)) / TAU + Params2.y;
        float pole = 1.0 - plat * plat;
        pole *= pole;
        float turb = (texture(Sampler1, vec2(plon * 2.0, plat * 0.8 + 0.5)).g - 0.5) * pole;
        float fine = (texture(Sampler1, vec2(plon * 5.0, plat * 2.6 + 0.3)).b - 0.5) * pole;
        float b1 = sin(plat * 13.0 + turb * 3.4 + fine * 1.2) * 0.5 + 0.5;
        float b2 = sin(plat * 33.0 + turb * 6.0) * 0.5 + 0.5;
        vec3 pale = mix(vec3(0.94, 0.88, 0.80), Accent1.rgb, 0.3);
        vec3 deep = mix(vec3(0.56, 0.40, 0.32), Accent0.rgb, 0.5) * 0.8;
        vec3 surf = mix(deep, pale, clamp(b1 * 0.75 + b2 * 0.3, 0.0, 1.0));
        // Owalna burza w jednym z pasów.
        vec2 sp = vec2(fract(plon * 1.0 + 0.3) - 0.5, plat + 0.32);
        float storm = exp(-dot(sp * vec2(5.0, 13.0), sp * vec2(5.0, 13.0)));
        surf = mix(surf, mix(Accent2.rgb, vec3(1.0, 0.92, 0.85), 0.45), storm * 0.75);

        float shadow = 1.0;
        float dl = dot(L, A);
        if (abs(dl) > 1.0e-4) {
            float tr = dot(C - hit, A) / dl;
            if (tr > 0.0) shadow = 1.0 - 0.7 * ringDensity(length(hit + L * tr - C) / rho);
        }
        float limb = 0.4 + 0.6 * sqrt(mu);
        vec3 col = surf * lit * limb * shadow * 1.1;
        col += Accent1.rgb * pow(1.0 - mu, 2.2) * (0.12 + 0.88 * lit) * 0.55;
        col += surf * 0.02;
        body = vec4(col * cover, cover);
    }

    // Poświata atmosfery wokół tarczy, od strony słońca.
    if (chord > rad) {
        vec3 side = normalize(d - C * cd);
        float sunSide = 0.25 + 0.75 * clamp(dot(side, L) * 0.5 + 0.5, 0.0, 1.0);
        glow = Accent1.rgb * exp(-(chord - rad) / (rad * 0.09)) * 0.35 * sunSide;
    }

    vec4 ring = vec4(0.0);
    float tRing = 1.0e9;
    float dA = dot(d, A);
    if (abs(dA) > 1.0e-4) {
        tRing = dot(C, A) / dA;
        if (tRing > 0.0) {
            vec3 rel = d * tRing - C;
            float dens = ringDensity(length(rel) / rho);
            if (dens > 0.0) {
                float along = dot(rel, L);
                float perp = length(rel - L * along);
                float sh = along < 0.0 ? smoothstep(rho * 0.96, rho * 1.04, perp) : 1.0;
                float light = 0.3 + 0.7 * abs(dot(A, L));
                vec3 rc = mix(vec3(0.9, 0.84, 0.74), Accent1.rgb, 0.28) * light * (0.12 + 0.88 * sh);
                float ra = dens * 0.88;
                ring = vec4(rc * ra, ra);
            }
        }
    }
    if (tRing < tHit) return ring + body * (1.0 - ring.a);
    return body + ring * (1.0 - body.a);
}

// Krater: misa ciemniejsza od strony światła, jasny wał od strony przeciwnej.
float craters(vec2 q, vec2 lxy, float cells, float chance, uint seed) {
    vec2 g = q * cells;
    vec2 cell = floor(g);
    vec3 r = rand3(uvec3(uvec2(ivec2(cell) + 64), seed));
    if (r.x > chance) return 0.0;
    vec2 c = cell + 0.3 + 0.4 * r.yz;
    float size = 0.14 + 0.18 * fract(r.x * 7.31);
    vec2 o = (g - c) / size;
    float k = length(o);
    if (k > 1.5) return 0.0;
    float bowl = 1.0 - smoothstep(0.7, 1.0, k);
    float rim = exp(-(k - 1.0) * (k - 1.0) / 0.03);
    return dot(-o, lxy) * bowl * 0.5 + dot(o, lxy) * rim * 0.35 - bowl * 0.06 + rim * 0.05;
}

// Księżyc: kula oświetlona zgodnie z fazą gry, z morzami i kraterami. Cała tarcza zasłania gwiazdy
// (rgb, a), a niebo gry przykrywa tylko oświetlona część (skyA), więc ciemna strona ma kolor nieba.
vec4 moon(vec3 d, float px, float alt, out vec3 glow, out float skyA) {
    glow = vec3(0.0);
    skyA = 0.0;
    vec3 C = MoonDir.xyz;
    float rad = MoonDir.w;
    float cd = dot(d, C);
    if (cd < cos(rad * 7.0)) return vec4(0.0);
    vec3 E = normalize(cross(vec3(1.0, 0.0, 0.0), C));
    vec3 F = cross(C, E);
    vec2 q = vec2(dot(d - C, E), dot(d - C, F)) / rad;
    float k = length(q);
    float phase = MoonInfo.x;
    vec3 L = vec3(sin(phase), 0.0, cos(phase));
    float vis = MoonInfo.y * smoothstep(-0.02, 0.05, alt);
    float day = MoonInfo.z;
    vec3 tint = mix(vec3(1.0, 0.7, 0.45), vec3(1.0), smoothstep(0.0, 0.25, alt));
    float litFrac = 0.5 + 0.5 * cos(phase);

    // Poświata wokół tarczy, silniejsza przy pełni.
    if (k > 1.0) {
        float e = (k - 1.0) * rad;
        glow = vec3(0.62, 0.72, 0.95) * (0.16 * exp(-e / (rad * 0.35)) + 0.035 * exp(-e / (rad * 2.5)))
                * litFrac * vis * (1.0 - 0.7 * day) * tint;
    }
    float cover = clamp((1.0 - k) * rad / px + 0.5, 0.0, 1.0);
    if (cover <= 0.0) return vec4(0.0);

    vec3 n = vec3(q, sqrt(max(1.0 - k * k, 0.0)));
    vec2 m = n.xy;
    float detail = texture(Sampler1, m * 0.8 + vec2(0.13, 0.66)).b;
    // Prawo Lommela-Seeligera: pełnia świeci równo aż do brzegu; terminator lekko poszarpany.
    float nl = dot(n, L) + (detail - 0.5) * 0.06;
    float mu0 = max(nl, 0.0);
    float lit = min(2.0 * mu0 / (mu0 + max(n.z, 0.05)), 1.25) * smoothstep(-0.03, 0.07, nl);
    // Kratery widać głównie przy terminatorze, gdzie cienie są długie.
    float grazing = 1.0 - smoothstep(0.1, 0.6, nl);
    vec2 lxy = L.xy / max(length(L.xy), 0.2) * min(length(L.xy) * 2.0, 1.0);

    // Morza: ciemne plamy z wolnego szumu; wyżyny jaśniejsze.
    float mar = texture(Sampler1, m * 0.21 + vec2(0.31, 0.17)).r * 0.65 + texture(Sampler1, m * 0.47 + vec2(0.72, 0.41)).g * 0.35;
    mar = smoothstep(0.46, 0.58, mar);
    vec3 albedo = mix(vec3(0.95, 0.93, 0.9), vec3(0.42, 0.44, 0.5), mar) * (0.95 + 0.08 * detail);
    float cr = craters(m, lxy, 3.0, 0.4, 11u) + 0.6 * craters(m, lxy, 6.5, 0.3, 12u);
    albedo *= 1.0 + cr * (0.25 + 0.75 * grazing) * (1.0 - 0.6 * mar);
    vec3 col = albedo * lit * 0.95 * tint;
    // Ciemną stronę słabo widać dzięki światłu odbitemu od ziemi.
    col += albedo * vec3(0.02, 0.025, 0.04) * (1.0 - lit) * (1.0 - day);
    col *= vis * cover * mix(1.0, 0.6, day);
    float on = cover * vis;
    skyA = on * clamp(lit * 1.6, 0.0, 1.0) * (1.0 - day) + on * 0.25 * (1.0 - day);
    return vec4(col, on);
}

// Położenie zasłony zorzy (z) w danym miejscu x: powolne fale i drobniejsze fałdy.
float auroraZ(float x, float base, float seed) {
    float drift = Params2.x;
    float n1 = texture(Sampler1, vec2(x * 0.003 + drift + seed, 0.21 + seed)).r;
    float n2 = texture(Sampler1, vec2(x * 0.012 - drift * 2.0 + seed, 0.57)).g;
    return base + (n1 - 0.5) * 40.0 + (n2 - 0.5) * 7.0;
}

// Jedna zasłona: pionowa, falująca wstęga między wysokością ok. 8 a 38, liczona z przecięcia z promieniem.
vec3 curtain(vec3 d, float base, float seed, float far) {
    float r = d.x / d.z;
    float z = base;
    for (int i = 0; i < 3; i++) z = mix(z, auroraZ(r * z, base, seed), 0.75);
    if (z > -4.0) return vec3(0.0);
    float x = r * z;
    float drift = Params2.x;
    // Dolna krawędź i wysokość zasłony falują wzdłuż niej.
    vec4 hn = texture(Sampler1, vec2(x * 0.004 - drift + seed, 0.45));
    float bottom = 8.0 + 4.5 * hn.r;
    float f = (d.y * z / d.z - bottom) / (13.0 + 13.0 * hn.g);
    if (f < -0.05 || f > 1.2) return vec3(0.0);
    float prof = smoothstep(-0.03, 0.05, f) * exp(-f * 2.2) * (1.0 - smoothstep(0.8, 1.15, f));
    float rays = texture(Sampler1, vec2(x * 0.06 + drift * 4.0 + seed, 0.83)).a * 0.6
            + texture(Sampler1, vec2(x * 0.15 - drift * 6.0 + seed, 0.31)).a * 0.4;
    rays = mix(0.6, 0.3 + 0.7 * smoothstep(0.4, 0.95, rays), far);
    float pulse = 0.05 + 1.6 * smoothstep(0.2, 0.85, texture(Sampler1, vec2(x * 0.007 - drift * 2.0 + seed, 0.11)).r);
    // Zasłona widziana z boku (fałda) świeci mocniej: dłuższa droga przez świecący gaz.
    float dzdx = auroraZ(x + 1.0, base, seed) - z;
    vec2 n = normalize(vec2(-dzdx, 1.0));
    float edge = min(1.0 / max(abs(dot(n, normalize(d.xz))), 0.2), 3.5);
    vec3 col = mix(vec3(0.12, 1.0, 0.45), Accent0.rgb * 1.3, smoothstep(0.12, 0.75, f));
    col = mix(col, vec3(1.0, 0.35, 0.55), (1.0 - smoothstep(-0.03, 0.03, f)) * 0.6);
    return col * prof * rays * pulse * edge * (1.0 - smoothstep(45.0, 110.0, abs(x)));
}

// Zorza polarna nad północnym horyzontem (-Z): dwie zasłony, obie wysoko nad terenem i mgłą.
vec3 aurora(vec3 d) {
    if (d.y < 0.05 || d.z > -0.1) return vec3(0.0);
    float far = smoothstep(0.08, 0.2, d.y);
    vec3 acc = curtain(d, -26.0, 0.0, far) + 0.6 * curtain(d, -46.0, 0.37, far);
    return acc * 0.6 * smoothstep(0.05, 0.16, d.y);
}

vec3 meteors(vec3 d, float px) {
    vec3 acc = vec3(0.0);
    for (int i = 0; i < 6; i++) {
        vec4 m0 = Meteors[i * 3];
        vec4 m1 = Meteors[i * 3 + 1];
        vec4 m2 = Meteors[i * 3 + 2];
        if (m2.x <= 0.0) continue;
        vec3 n = cross(m0.xyz, m1.xyz);
        float dn = dot(d, n);
        if (abs(dn) > 0.03) continue;
        float along = atan(dot(d, m1.xyz), dot(d, m0.xyz));
        float x = m0.w - along;
        float len = max(m1.w, 1.0e-4);
        if (x < -0.03 || x > len + 0.03) continue;
        float w = max(m2.y, px * 0.6);
        float k = clamp(x / len, 0.0, 1.0);
        float width = max(mix(w, w * 0.35, k), px * 0.5);
        float tail = x >= 0.0 ? pow(1.0 - k, 1.6) * exp(-dn * dn / (2.0 * width * width)) : 0.0;
        float hs = w * 1.7;
        float head = exp(-(x * x + dn * dn) / (2.0 * hs * hs));
        vec3 tailCol = mix(vec3(0.75, 0.9, 1.0), Accent1.rgb, 0.55);
        acc += m2.x * (vec3(1.0, 0.97, 0.92) * head * 2.4 + tailCol * tail * 1.2);
    }
    return acc * smoothstep(0.0, 0.07, d.y);
}

// Sylwetka gór w tle menu: wysokość (sinus kąta) w danym azymucie, z grzbietami.
float ridge(float az, float seed, float base, float amp) {
    float u = az / TAU;
    float n1 = texture(Sampler1, vec2(u * 3.0 + seed, 0.62 + seed)).r;
    float n2 = texture(Sampler1, vec2(u * 9.0 + seed, 0.27 + seed)).g;
    float n3 = texture(Sampler1, vec2(u * 27.0 + seed, 0.81)).b;
    float peaks = 1.0 - abs(n2 * 2.0 - 1.0);
    float h = n1 * 0.5 + peaks * peaks * 0.38 + n3 * 0.12;
    return base + amp * h;
}

// ------------------------------------------------------------------ End: czarna dziura

vec3 diskColor(float h) {
    vec3 c0 = mix(vec3(0.6, 0.1, 0.03), Accent0.rgb * 0.7, 0.55);
    vec3 c1 = mix(vec3(1.0, 0.5, 0.16), Accent1.rgb, 0.5);
    vec3 c2 = vec3(1.0, 0.88, 0.74);
    vec3 c3 = vec3(0.82, 0.9, 1.0);
    vec3 c = mix(c0, c1, smoothstep(0.12, 0.5, h));
    c = mix(c, c2, smoothstep(0.45, 0.9, h));
    return mix(c, c3, smoothstep(0.95, 1.6, h));
}

// Ile komórek szumu wypada na piksel; powyżej ~1 tekstura miga szachownicą, więc warstwa gaśnie do średniej.
float diskDetail(float fpLr, float fpU, float fr, float fu, float cells) {
    return 1.0 - smoothstep(0.35, 1.2, max(fpLr * fr, fpU * fu) * cells);
}

// Światło dysku w punkcie przecięcia: wiry obracające się różnicowo, efekt Dopplera i ucieczka grawitacyjna.
// pxw: ślad piksela w jednostkach dysku (bez skrótu perspektywicznego i soczewkowania).
vec4 diskSample(vec3 pc, float rc, vec3 ray, vec3 N, vec3 e1, vec3 e2, float pxw) {
    float phi = atan(dot(pc, e2), dot(pc, e1));
    float omega = 0.3 * pow(HOLE_IN / rc, 1.5);
    float u = (phi - omega * Params.x) / TAU;
    float lr = log(rc);
    // Dysk widziany z boku: promieniowo piksel obejmuje 1/|cos| razy więcej.
    float fpLr = pxw / (rc * max(abs(dot(ray, N)), 0.08));
    float fpU = pxw / (rc * TAU);
    float n1 = texture(Sampler1, vec2(u * 2.0, lr * 1.1 + 0.13)).r;
    float n2 = texture(Sampler1, vec2(u * 5.0 + 0.3, lr * 3.7 + 0.61)).g;
    float n3 = texture(Sampler1, vec2(u * 1.0 + 0.7, lr * 11.0 + 0.27)).b;
    // Kanały r/g/b mają oktawy od 4, 8 i 32 komórek na teksturę; liczone po ważonej średniej oktaw.
    float swirl = 0.5 + (n1 - 0.5) * 0.45 * diskDetail(fpLr, fpU, 1.1, 2.0, 10.0)
                      + (n2 - 0.5) * 0.35 * diskDetail(fpLr, fpU, 3.7, 5.0, 20.0)
                      + (n3 - 0.5) * 0.2 * diskDetail(fpLr, fpU, 11.0, 1.0, 56.0);
    float x = (rc - HOLE_IN) / (HOLE_OUT - HOLE_IN);
    float prof = smoothstep(-0.02, 0.05, x) * (1.0 - smoothstep(0.35, 1.0, x));
    float dens = prof * (0.25 + 1.0 * smoothstep(0.32, 0.72, swirl));

    vec3 orb = normalize(cross(N, pc));
    float beta = min(sqrt(0.5 / max(rc - 1.0, 0.5)), 0.7);
    float dop = sqrt(1.0 - beta * beta) / (1.0 - beta * dot(orb, -ray));
    float g = dop * sqrt(max(1.0 - 1.0 / rc, 0.0));
    float heat = pow(HOLE_IN / rc, 0.9) * g;
    float I = pow(g, 2.6) * pow(HOLE_IN / rc, 1.2) * 2.8;
    float a = clamp(dens * 0.9, 0.0, 0.95);
    return vec4(diskColor(heat) * I * a, a);
}

// Promień od kamery śledzony wstecz wokół czarnej dziury (Schwarzschild, jednostki: promień horyzontu).
// Liczony w płaszczyźnie orbity światła: u = 1/r jako funkcja kąta, u'' = 1,5 u^2 - u, dla każdego piksela
// (wzór na słabe ugięcie myli się o stopień i zostawia szew). Zwraca kierunek,
// z którego naprawdę przychodzi światło tła; dysk w disk, wpadnięcie w horyzont w captured.
vec3 blackHole(vec3 d, float pxa, out vec4 disk, out float captured) {
    vec3 H = HoleDir.xyz;
    float D = HoleDir.w;
    disk = vec4(0.0);
    captured = 0.0;
    float c = dot(d, H);
    float s = sqrt(max(1.0 - c * c, 0.0));
    if (s < 1.0e-5) {
        captured = c > 0.0 ? 1.0 : 0.0;
        return d;
    }
    vec3 ey = (d - H * c) / s;

    vec3 ex = -H;
    vec3 N = HoleDisk.xyz;
    vec3 e1 = normalize(cross(N, abs(N.y) < 0.9 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0)));
    vec3 e2 = cross(N, e1);
    float nx = dot(ex, N);
    float ny = dot(ey, N);
    float u = 1.0 / D;
    float du = c / (D * s);
    float phi = 0.0;
    float g = nx;
    vec3 col = vec3(0.0);
    float trans = 1.0;
    float phiEnd = -1.0;
    // Kolejne obrazy dysku (pod spodem cienia, pierścień) są coraz cieńsze: ślad piksela rośnie.
    float pxw = pxa * D;
    for (int i = 0; i < 200; i++) {
        float h = clamp(0.1 - 0.12 * u, 0.02, 0.1);
        float a = 1.5 * u * u - u;
        float un = u + h * du + 0.5 * h * h * a;
        float dun = du + 0.5 * h * (a + 1.5 * un * un - un);
        float phin = phi + h;
        float gn = cos(phin) * nx + sin(phin) * ny;
        if (g * gn < 0.0) {
            // Przejście przez płaszczyznę dysku.
            float f = g / (g - gn);
            float uc = mix(u, un, f);
            if (uc > 1.0 / HOLE_OUT && uc < 1.0 / (HOLE_IN * 0.9)) {
                float pcPhi = phi + h * f;
                float rc = 1.0 / uc;
                vec3 radial = cos(pcPhi) * ex + sin(pcPhi) * ey;
                vec3 tang = -sin(pcPhi) * ex + cos(pcPhi) * ey;
                vec3 ray = normalize(-mix(du, dun, f) * rc * rc * radial + rc * tang);
                vec4 e = diskSample(radial * rc, rc, ray, N, e1, e2, pxw);
                col += trans * e.rgb;
                trans *= 1.0 - e.a;
                pxw *= 4.0;
            }
        }
        if (un <= 0.0) {
            phiEnd = phi + h * u / (u - un);
            break;
        }
        u = un;
        du = dun;
        phi = phin;
        g = gn;
        if (u > 1.0 || trans < 0.01) break;
    }
    disk = vec4(col, 1.0 - trans);
    if (phiEnd < 0.0) {
        captured = 1.0;
        return d;
    }
    // Po ucieczce światło biegnie promieniście od dziury.
    return cos(phiEnd) * ex + sin(phiEnd) * ey;
}

vec4 endSky(vec3 wd) {
    vec4 disk;
    float captured;
    float pxa = max(max(length(dFdx(wd)), length(dFdy(wd))), 1.0e-4);
    vec3 ld = blackHole(wd, pxa, disk, captured);
    float px = clamp(max(length(dFdx(ld)), length(dFdy(ld))), 1.0e-4, 0.02);
    vec3 bg = deepSpace(ld, px, 1.0, 0.0, 1.0, 1.0) + vec3(0.006, 0.004, 0.014);
    // Błysk Endu z gry, w kierunku podanym przez grę.
    float fc = 1.0 - dot(wd, FlashDir.xyz);
    bg += mix(vec3(0.8, 0.62, 1.0), Accent1.rgb, 0.3) * FlashDir.w * (0.5 * exp(-fc * 60.0) + 0.18 * exp(-fc * 6.0));
    vec3 col = disk.rgb + bg * (1.0 - disk.a) * (1.0 - captured);
    // Lekka poświata wokół cienia (pierścień fotonowy w świetle tła).
    float hc = dot(wd, HoleDir.xyz);
    float ang = sqrt(max(2.0 * (1.0 - hc), 0.0)) * HoleDir.w;
    col += Accent1.rgb * 0.05 * exp(-abs(ang - 2.75) * 3.0) * (1.0 - captured);
    return vec4(col, 1.0);
}

// ------------------------------------------------------------------

void main() {
    vec3 wd = normalize(worldPos);
    int mode = int(Toggles.z + 0.5);
    if (mode == 1) {
        fragColor = endSky(wd);
        return;
    }
    float px = max(max(length(dFdx(wd)), length(dFdy(wd))), 1.0e-4);
    vec3 sd = normalize(mat3(StarRot) * wd);
    float night = Params.y;
    float ready = Params.w;
    // Tło GUI (tryb 2 bez gór) to sam kosmos: bez horyzontu, zorzy i przygaszania nisko na niebie.
    bool space = mode == 2 && Toggles.w < 0.5;
    float alt = space ? 1.0 : wd.y;
    float low = 1.0 - smoothstep(0.0, 0.55, alt);
    float extDiffuse = smoothstep(-0.02, 0.3, alt);
    float extStars = smoothstep(-0.015, 0.12, alt) * (0.55 + 0.45 * smoothstep(0.0, 0.4, alt));

    vec3 color = vec3(0.0);
    float alpha = 0.0;
    if (night > 0.002) {
        color = deepSpace(sd, px, night, low, extDiffuse, extStars);
        if (Toggles.x > 0.5) {
            vec3 glow;
            vec4 pl = planet(sd, px, glow) * (ready * smoothstep(-0.01, 0.08, alt) * night);
            color = pl.rgb + color * (1.0 - pl.a) + glow * ready * extDiffuse * night;
            alpha = pl.a;
        }
    }
    if (MoonDir.w > 0.0) {
        vec3 glow;
        float skyA;
        vec4 mo = moon(sd, px, alt, glow, skyA);
        color = mo.rgb + color * (1.0 - mo.a) + glow;
        alpha = skyA + alpha * (1.0 - skyA);
    }
    if (night > 0.002 && !space) {
        // Poświata nad horyzontem.
        color += vec3(0.012, 0.02, 0.045) * exp(-max(alt, 0.0) * 7.0) * smoothstep(-0.06, 0.0, alt) * night;
        if (Toggles.y > 0.5) {
            color += aurora(wd) * ready * pow(night, 1.5);
        }
    }
    color += meteors(wd, px);

    if (mode == 2) {
        // Tło menu: własne niebo pod gwiazdami, a na dole opcjonalnie góry.
        vec3 base = space ? vec3(0.012, 0.014, 0.035) + Accent0.rgb * 0.012
                : mix(vec3(0.05, 0.062, 0.13) + Accent0.rgb * 0.025, vec3(0.008, 0.012, 0.04), smoothstep(-0.05, 0.6, alt));
        color = color + base * (1.0 - alpha);
        if (Toggles.w > 0.5) {
            float az = atan(wd.x, -wd.z);
            float farR = ridge(az, 0.0, 0.0, 0.14);
            float nearR = ridge(az, 0.43, -0.03, 0.1);
            float cf = clamp((farR - alt) / px + 0.5, 0.0, 1.0);
            float cn = clamp((nearR - alt) / px + 0.5, 0.0, 1.0);
            vec3 haze = mix(vec3(0.03, 0.04, 0.085), Accent0.rgb * 0.06, 0.2) * (0.7 + 0.3 * smoothstep(-0.1, farR, alt));
            color = mix(color, haze, cf);
            color = mix(color, vec3(0.006, 0.008, 0.017), cn);
        }
        alpha = 1.0;
    }

    fragColor = vec4(color, alpha);
}
