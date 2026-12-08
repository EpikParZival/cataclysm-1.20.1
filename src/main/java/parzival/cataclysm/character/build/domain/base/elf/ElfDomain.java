package parzival.cataclysm.character.build.domain.base.elf;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.domain.Domain;

/** Elf, a base domain (a species). No perks yet. */
public final class ElfDomain extends Domain {

    public static final ElfDomain INSTANCE = new ElfDomain();

    private ElfDomain() {
        super(new Identifier(Cataclysm.MOD_ID, "domain/elf"), Layer.BASE);
    }

    @Override
    public Text name() {
        return Text.literal("Elf");
    }
}
