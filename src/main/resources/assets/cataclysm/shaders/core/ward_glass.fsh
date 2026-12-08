#version 150
uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec2 ScreenSize;
in float vertexDistance;
in vec4 vertexColor;
out vec4 fragColor;
void main(){
    // In pixels, as the roar's glass is (2026-12-08: "Yes make it pixilated too"): each block of the screen this many
    // pixels across is drawn as one, in the colour the glass has at the block's middle, its brightness in steps each
    // about four tenths above the one below, so faint glass and a bright flare both show them.
    float block=max(2.0,floor(ScreenSize.y/240.0));
    vec2 shift=(floor(gl_FragCoord.xy/block)+.5)*block-gl_FragCoord.xy;
    vec4 c=clamp(vertexColor+dFdx(vertexColor)*shift.x+dFdy(vertexColor)*shift.y,0.,1.);
    if(c.a<1./255.)discard;
    float a=min(1.,exp2(floor(log2(c.a)*2.+.5)*.5));
    vec3 rgb=floor(c.rgb*16.+.5)/16.;
    float d=vertexDistance+dFdx(vertexDistance)*shift.x+dFdy(vertexDistance)*shift.y;
    float fog=d<=FogStart?1.:d>=FogEnd?0.:smoothstep(FogEnd,FogStart,d);
    fragColor=vec4(rgb,a)*ColorModulator*fog;
}
