package parzival.cataclysm.character.build.power.illagerrts.rts.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.nbt.*;
import net.minecraft.text.Text;
import parzival.cataclysm.character.build.power.illagerrts.rts.*;

public final class RtsScreen extends Screen {
    private int tab, left, panel, page;
    private boolean chooseCaptain;
    private parzival.cataclysm.character.build.power.illagerrts.raid.CaptainKind captain;
    private BuildingKind kind=BuildingKind.CAMP;
    public RtsScreen(){super(Text.literal("Illager Command Table"));}
    @Override public boolean shouldPause(){return false;}
    public void refresh(){clearChildren();init();}
    private void button(String label,int x,int y,int w,Runnable action){addDrawableChild(ButtonWidget.builder(Text.literal(label),b->action.run()).dimensions(x,y,w,20).build());}
    @Override protected void init(){
        panel=Math.min(620,width-24);left=(width-panel)/2;
        int third=(panel-24)/3;
        button("Buildings",left+8,52,third,()->{chooseCaptain=false;tab=0;page=0;refresh();});
        button("Raids",left+12+third,52,third,()->{chooseCaptain=false;tab=1;page=0;refresh();});
        button("Settlements",left+16+third*2,52,third,()->{chooseCaptain=false;tab=2;page=0;refresh();});
        if(tab==0){
            for(BuildingKind k:BuildingKind.values())button(k.title,left+8+k.ordinal()*(third+4),79,third,()->{kind=k;refresh();});
            button("Import .litematic",left+10,height-54,(panel-28)/2,()->RtsClient.importFile(kind));
            boolean enough=RtsClient.snapshot.getInt("Materials")>=kind.cost;
            button(enough?"Choose building location":"Insufficient materials",left+18+(panel-28)/2,height-54,(panel-28)/2,()->{if(enough)RtsClient.build(kind);else RtsClient.tell("Insufficient materials.");});
            for(var element:RtsClient.snapshot.getList("Buildings",NbtElement.COMPOUND_TYPE)){var job=(NbtCompound)element;
                if(job.getString("Title").equals(kind.title)&&!job.getBoolean("Complete")){
                    button("Cancel",left+panel-80,height-78,70,()->RtsClient.send(4,null,null,job.getString("Id"),0));break;
                }
            }
        }else if(tab==1 && chooseCaptain){
            var choices=parzival.cataclysm.character.build.power.illagerrts.raid.CaptainKind.values();
            for(int i=0;i<choices.length;i++){
                var k=choices[i];button((captain==k?"[Selected] ":"")+k.title,left+10,94+i*23,panel-20,()->{captain=k;refresh();});
            }
            button("Dismiss Royal Guards",left+10,163,panel-20,()->{
                RtsClient.send(RtsNetwork.DISMISS_ROYAL_GUARDS,null,null,null,0);close();
            });
            int half=(panel-24)/2;
            button("Back",left+10,height-38,half,()->{chooseCaptain=false;refresh();});
            button("Summon Escort",left+14+half,height-38,half,()->{
                RtsClient.send(RtsNetwork.SUMMON_ROYAL_GUARDS,null,null,null,captain.ordinal());close();
            });
        }else if(tab==1){
            int half=(panel-24)/2;
            boolean defensive=RtsClient.snapshot.getBoolean("DefensiveRaid");
            button((defensive?"":"[Selected] ")+"Attacking Raid",left+10,80,half,()->RtsClient.send(6,null,null,null,0));
            button((defensive?"[Selected] ":"")+"Defensive Raid",left+14+half,80,half,()->RtsClient.send(6,null,null,null,1));
            int row=22, rows=Math.max(1,Math.min(5,(height-188)/row));page=Math.min(page,4/rows);
            int[] costs=RtsClient.snapshot.getIntArray("Costs"),population=RtsClient.snapshot.getIntArray("RequiredPopulation");
            for(RaidOption option:RaidOption.values()){
                int i=option.ordinal();if(i<page*rows||i>=(page+1)*rows)continue;int cost=costs.length==5?costs[i]:option.cost(),pop=population.length==5?population[i]:option.population();
                String chosen=RtsClient.snapshot.getInt("SelectedRaid")==i?"[Selected] ":"";
                button(chosen+option.title+"  |  "+cost+" materials  |  "+pop+" population",left+10,106+(i-page*rows)*row,panel-20,()->RtsClient.send(5,null,null,null,i));
            }
            if(page>0)button("Previous",left+10,height-82,90,()->{page--;refresh();});
            if((page+1)*rows<5)button("Next",left+panel-100,height-82,90,()->{page++;refresh();});
            button("Stop Raids / Retreat ("+RtsClient.snapshot.getInt("ActiveRaids")+")",left+10,height-58,half,()->RtsClient.send(7,null,null,null,0));
            button("Royal Guards",left+14+half,height-58,half,()->{
                var last=parzival.cataclysm.character.build.power.illagerrts.raid.CaptainKind.byId(RtsClient.snapshot.getString("RoyalCaptain"));
                captain=last==null?parzival.cataclysm.character.build.power.illagerrts.raid.CaptainKind.ILLUSIONER:last;
                chooseCaptain=true;refresh();
            });
        }else{
            int half = (panel - 24) / 2;
            button("Via Selected Area", left+10, 82, half, () -> RtsClient.area(false));
            button("Defense Area", left+14+half, 82, half, () -> RtsClient.area(true));
            var areas=RtsClient.snapshot.getList("Areas",NbtElement.COMPOUND_TYPE);
            int rows = Math.max(1, (height-166)/24);
            page = Math.min(page, Math.max(0, areas.size()-1)/rows);
            int start = page * rows;
            for(int i=start;i<Math.min(areas.size(),start+rows);i++){
                var area=areas.getCompound(i);int y=112+(i-start)*24;
                button("Remove",left+panel-80,y,70,()->RtsClient.send(3,null,null,area.getString("Id"),0));
            }
            if(page>0)button("Previous",left+10,height-54,90,()->{page--;refresh();});
            if(start+rows<areas.size())button("Next",left+panel-100,height-54,90,()->{page++;refresh();});
        }
        button("Close",left+panel-70,15,60,this::close);
    }
    @Override public void render(DrawContext context,int mouseX,int mouseY,float delta){
        renderBackground(context);context.fill(left,8,left+panel,height-16,0xED141820);
        context.drawTextWithShadow(textRenderer,title,left+10,18,0xE9D5A0);
        context.drawTextWithShadow(textRenderer,"Materials: "+RtsClient.snapshot.getInt("Materials")+"   Population: "+RtsClient.snapshot.getInt("Population")+"   Villager kills: "+RtsClient.snapshot.getInt("Kills"),left+10,37,0xDBE6EE);
        if(tab==0){
            var t=RtsClient.template(kind);int y=108;
            context.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(t.getString("Name"),panel-84),left+10,y,0xA6FFD2);
            context.drawTextWithShadow(textRenderer,kind.cost+" materials  |  "+kind.minutes+" min  |  "+kind.workers()+" workers",left+10,y+15,0xFFFFFF);
            context.drawTextWithShadow(textRenderer,t.getInt("Width")+" x "+t.getInt("Height")+" x "+t.getInt("Length")+"  |  "+t.getInt("Blocks")+" blocks",left+10,y+29,0xB6C1CD);
            context.drawTextWrapped(textRenderer,Text.literal(kind.effect),left+10,y+44,panel-84,0xDBE6EE);
            int[] preview=t.getIntArray("Preview");int px=left+panel-62,py=y;
            context.fill(px-1,py-1,px+49,py+49,0xFF090D12);
            if(preview.length==576)for(int z=0;z<24;z++)for(int x=0;x<24;x++)if(preview[z*24+x]!=0)context.fill(px+x*2,py+z*2,px+x*2+2,py+z*2+2,preview[z*24+x]);
            var jobs=RtsClient.snapshot.getList("Buildings",NbtElement.COMPOUND_TYPE);
            int count=0;for(var element:jobs){var job=(NbtCompound)element;if(job.getString("Title").equals(kind.title))count++;}
            if(height>270)context.drawTextWithShadow(textRenderer,"Built or queued: "+count+"  |  Effect radius: "+RtsClient.snapshot.getInt("Radius")+" blocks",left+10,y+69,0xB6C1CD);
            for(var element:jobs){var job=(NbtCompound)element;if(job.getString("Title").equals(kind.title)&&!job.getBoolean("Complete")){
                int percent=job.getInt("Work")*100/Math.max(1,job.getInt("Duration"));
                context.drawTextWithShadow(textRenderer,textRenderer.trimToWidth("Construction: "+percent+"%  |  "+(job.getBoolean("Blocked")?"Blocked / no access":percent>=100?"Placing remaining blocks":job.getInt("Speed")+"x speed"),panel-100),left+10,height-70,0xA6FFD2);break;
            }}
        }else if(tab==1 && chooseCaptain){
            context.drawTextWithShadow(textRenderer,"Choose one Royal Guard captain",left+10,78,0xE9D5A0);
            if(height>=257)context.drawTextWrapped(textRenderer,Text.literal("Dismiss sends your current escort away."),left+10,189,panel-20,0xB6C1CD);
        }else if(tab==1){
            int selected=RtsClient.snapshot.getInt("SelectedRaid");int[] waves=RtsClient.snapshot.getIntArray("Waves");
            context.drawTextWrapped(textRenderer,Text.literal("Blow the Seek horn to start the selected raid ("+(waves.length==5?waves[selected]:3)+" waves). Free Raid has no requirements."),left+10,height-34,panel-20,0xB6C1CD);
        }else{
            var areas = RtsClient.snapshot.getList("Areas", NbtElement.COMPOUND_TYPE);
            int rows = Math.max(1, (height-166)/24), start = page * rows;
            for (int i = start; i < Math.min(areas.size(), start+rows); i++) {
                var area = areas.getCompound(i);
                String label = area.getBoolean("Defense") ? "Defense area " : "Settlement ";
                context.drawTextWithShadow(textRenderer, label + (i+1) + "  |  " + area.getInt("Size") + " blocks",
                        left+10, 118+(i-start)*24, 0xDBE6EE);
            }
            context.drawTextWrapped(textRenderer, Text.literal("Residents need a bell. Sentries hold their posts and fire within 12 blocks or when attacked."),
                    left+10, height-31, panel-20, 0xB6C1CD);
        }
        super.render(context,mouseX,mouseY,delta);
    }
}
