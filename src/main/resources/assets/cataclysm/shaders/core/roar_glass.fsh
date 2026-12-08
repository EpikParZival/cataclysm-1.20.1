#version 150
uniform sampler2D Sampler0;
in vec4 clipPos;
in vec4 optical;
in vec2 bend;
out vec4 fragColor;
void main(){
    // In pixels (2026-12-08: "Yes, it should be pixelated"): each block of the screen this many pixels across is drawn
    // as one, from what the glass is at the block's middle, and its rim and shine come in a few flat steps.
    vec2 size=vec2(textureSize(Sampler0,0));
    float block=max(2.0,floor(size.y/240.0));
    vec2 middle=(floor(gl_FragCoord.xy/block)+.5)*block;
    vec2 shift=middle-gl_FragCoord.xy;
    vec4 o=optical+dFdx(optical)*shift.x+dFdy(optical)*shift.y;
    vec2 b=bend+dFdx(bend)*shift.x+dFdy(bend)*shift.y;
    vec2 uv=middle/size;
    float edge=floor(clamp(o.r,0.,1.)*5.+.5)/5.;
    float shine=floor(clamp(o.g,0.,1.)*4.+.5)/4.;
    float rim=edge*edge;
    vec2 ar=vec2(1.0,size.x/size.y);
    vec2 offset=b*ar*(.003+.011*rim);
    vec3 transmitted=texture(Sampler0,clamp(uv-offset,.001,.999)).rgb;
    // The compressed reflection scrolls in the opposite direction to the transmitted image.
    vec3 reflected=texture(Sampler0,clamp(uv+b*ar*(.018+.065*rim),.002,.998)).rgb;
    vec3 sky=mix(vec3(.29,.31,.29),vec3(.69,.84,.94),clamp(o.b,0.,1.));
    vec3 sheen=mix(reflected,sky,.26)+vec3(.97,.98,1.0)*shine*.66;
    vec3 color=mix(transmitted,sheen,.09+.48*rim)+vec3(.12,.17,.19)*rim;
    fragColor=vec4(color,clamp(o.a,0.,1.)*(.22+.43*rim+.16*shine));
}
