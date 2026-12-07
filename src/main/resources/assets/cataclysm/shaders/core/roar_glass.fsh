#version 150
uniform sampler2D Sampler0;
in vec4 clipPos;
in vec4 optical;
in vec2 bend;
out vec4 fragColor;
void main(){
    vec2 uv=clipPos.xy/clipPos.w*.5+.5;
    float rim=optical.r*optical.r;
    vec2 ar=vec2(1.0,float(textureSize(Sampler0,0).x)/float(textureSize(Sampler0,0).y));
    vec2 offset=bend*ar*(.003+.011*rim);
    vec3 transmitted=texture(Sampler0,clamp(uv-offset,.001,.999)).rgb;
    // The compressed reflection scrolls in the opposite direction to the transmitted image.
    vec3 reflected=texture(Sampler0,clamp(uv+bend*ar*(.018+.065*rim),.002,.998)).rgb;
    vec3 sky=mix(vec3(.29,.31,.29),vec3(.69,.84,.94),optical.b);
    vec3 sheen=mix(reflected,sky,.26)+vec3(.97,.98,1.0)*optical.g*.66;
    vec3 color=mix(transmitted,sheen,.09+.48*rim)+vec3(.12,.17,.19)*rim;
    fragColor=vec4(color,optical.a*(.22+.43*rim+.16*optical.g));
}
