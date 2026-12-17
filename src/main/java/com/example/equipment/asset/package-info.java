/** 備品台帳: one row per physical item, identified by its asset number. */
@NullMarked
@KoikiModule(
        name = "asset",
        tier = ModuleTier.SIMPLE,
        persistence = PersistenceTechnology.JPA,
        persistenceModel = PersistenceModel.SHARED)
package com.example.equipment.asset;

import org.jspecify.annotations.NullMarked;
import org.koikifw.architecture.KoikiModule;
import org.koikifw.architecture.ModuleTier;
import org.koikifw.architecture.PersistenceModel;
import org.koikifw.architecture.PersistenceTechnology;
