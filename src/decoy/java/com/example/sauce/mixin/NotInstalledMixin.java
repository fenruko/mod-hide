package com.example.sauce.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Optional support for a mod that is not there. */
@Pseudo
@Mixin(targets = "not.installed.Thing")
abstract class NotInstalledMixin { }
