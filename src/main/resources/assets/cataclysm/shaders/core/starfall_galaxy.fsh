#version 150

uniform sampler2D Sampler0;
uniform float DomainRadiusSquared;
uniform vec2 DomainCenter;
in vec2 localXZ;
in vec2 cloudUv;
in vec2 starUv;
out vec4 fragColor;

void main() {
    if (dot(localXZ - DomainCenter, localXZ - DomainCenter) > DomainRadiusSquared) discard;
    vec3 sky = texture(Sampler0, cloudUv).rgb;
    vec3 foreground = texture(Sampler0, starUv).rgb;
    // Isolate only bright foreground stars, leaving the dark space between clouds intact.
    vec3 spark = max(foreground - vec3(0.37), vec3(0.0)) * vec3(0.41, 0.54, 0.62);
    fragColor = vec4(sky + spark, 1.0);
}
