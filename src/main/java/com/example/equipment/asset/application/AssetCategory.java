package com.example.equipment.asset.application;

import java.util.Arrays;
import java.util.Optional;

/** Fixed equipment categories. The code is stored; the label is shown and published. */
public enum AssetCategory {
    LAPTOP("ノートPC"),
    MONITOR("モニター"),
    PROJECTOR("プロジェクター"),
    CAMERA("カメラ"),
    AUDIO("音響機器"),
    NETWORK("ネットワーク機器"),
    TABLET("タブレット"),
    OTHER("その他");

    private final String label;

    AssetCategory(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public String code() {
        return name();
    }

    public static Optional<AssetCategory> fromCode(String code) {
        return Arrays.stream(values()).filter(value -> value.name().equals(code)).findFirst();
    }
}
