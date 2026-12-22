package dev.fenruko.modhide.mixin;

import com.terraformersmc.modmenu.gui.ModsScreen;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ModsScreen.class)
public interface ModsScreenAccessor {
	@Accessor("previousScreen")
	@Nullable Screen modhide$previousScreen();
}
