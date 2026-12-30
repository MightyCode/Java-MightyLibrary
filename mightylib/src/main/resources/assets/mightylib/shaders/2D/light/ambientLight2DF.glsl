// A zone of ambient light written into the light image (blend ALPHA): its linear color, and its part as the alpha, 1
// out of its fades (the zone replaces exactly what is under it).
in vec2 zonePlace;
flat in vec2 zoneSize;
flat in vec4 zoneFade;
flat in vec4 zoneColor;

out vec4 FragColor;

// The part of the zone at this distance inside one of its edges. The image is linear: squared, the fade is even once
// encoded in sRGB, from the light left of what is under a darker zone, from the light of a brighter one.
float edgePart(float distance, float fade) {
    if (fade <= 0.0)
        return 1.0;
    float t = clamp(distance / fade, 0.0, 1.0);
    return zoneColor.w > 0.5 ? 1.0 - (1.0 - t) * (1.0 - t) : t * t;
}

void main()
{
    vec2 end = zoneSize - zonePlace;
    float part = edgePart(zonePlace.x, zoneFade.x) * edgePart(zonePlace.y, zoneFade.y)
            * edgePart(end.x, zoneFade.z) * edgePart(end.y, zoneFade.w);
    FragColor = vec4(zoneColor.rgb, part);
}
