#version 150

in vec3 Position;
in vec2 UV0;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform float GameTime;

out vec2 localXZ;
out vec2 cloudUv;
out vec2 starUv;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    localXZ = Position.xz;
    // Whole tile offsets match at midnight when Minecraft's GameTime wraps.
    cloudUv = UV0 + GameTime * vec2(-1.0, 2.0);
    starUv = vec2(-UV0.y, UV0.x) * 0.73 + vec2(0.31, 0.58) + GameTime * vec2(5.0, -4.0);
}
