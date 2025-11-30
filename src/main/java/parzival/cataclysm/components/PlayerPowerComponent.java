package parzival.cataclysm.components;

import dev.onyxstudios.cca.api.v3.component.ComponentV3;
import java.util.HashSet;
import java.util.Set;

public interface PlayerPowerComponent extends ComponentV3 {
    Set<String> getPowers();
    void addPower(String id);
    void removePower(String id);
    boolean hasPower(String id);
}
