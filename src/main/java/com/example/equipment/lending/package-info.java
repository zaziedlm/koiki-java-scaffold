/** 予約・貸出: reservation, approval, lending and return of ledger items. */
@NullMarked
@KoikiModule(
        name = "lending",
        tier = ModuleTier.RICH,
        persistence = PersistenceTechnology.JPA,
        persistenceModel = PersistenceModel.SHARED)
package com.example.equipment.lending;

import org.jspecify.annotations.NullMarked;
import org.koikifw.architecture.KoikiModule;
import org.koikifw.architecture.ModuleTier;
import org.koikifw.architecture.PersistenceModel;
import org.koikifw.architecture.PersistenceTechnology;
