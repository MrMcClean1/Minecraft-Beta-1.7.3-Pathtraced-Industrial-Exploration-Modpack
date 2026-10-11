package com.alexmcclellan.packtest;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Further test steps, run after the ones in PackTest.plan. */
final class Extra {
    private Extra() {}

    static final List<Consumer<Minecraft>> STEPS = new ArrayList<>();
}
