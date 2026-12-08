#version 150

in vec3 Position;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 localXZ;
out vec4 texProj0;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    localXZ = Position.xz;
    // Projected onto the screen as the End portal is (vanilla's projection_from_position).
    vec4 p = gl_Position * 0.5;
    texProj0 = vec4(p.x + p.w, p.y + p.w, gl_Position.z, gl_Position.w);
}
