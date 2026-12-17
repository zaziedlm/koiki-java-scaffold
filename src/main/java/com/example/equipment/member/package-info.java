/** 利用者管理: registers users through the Framework Identity and keeps their display names. */
@NullMarked
@KoikiModule(
        name = "member",
        tier = ModuleTier.SIMPLE,
        persistence = PersistenceTechnology.JPA,
        persistenceModel = PersistenceModel.SHARED)
package com.example.equipment.member;

import org.jspecify.annotations.NullMarked;
import org.koikifw.architecture.KoikiModule;
import org.koikifw.architecture.ModuleTier;
import org.koikifw.architecture.PersistenceModel;
import org.koikifw.architecture.PersistenceTechnology;
