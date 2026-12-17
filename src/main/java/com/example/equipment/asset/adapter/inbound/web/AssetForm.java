package com.example.equipment.asset.adapter.inbound.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Ledger entry form. The asset number is used only when registering. */
public class AssetForm {

    @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9-]{0,29}",
            message = "資産番号は英数字とハイフンで30文字以内です（例：PC-0001）。")
    private String assetNumber = "";

    @NotBlank(message = "名称を入力してください。")
    @Size(max = 100, message = "名称は100文字以内で入力してください。")
    private String name = "";

    @NotBlank(message = "分類を選んでください。")
    private String category = "";

    @NotBlank(message = "保管場所を入力してください。")
    @Size(max = 100, message = "保管場所は100文字以内で入力してください。")
    private String location = "";

    @Size(max = 500, message = "備考は500文字以内で入力してください。")
    private String note = "";

    private long version;

    public String getAssetNumber() {
        return assetNumber;
    }

    public void setAssetNumber(String assetNumber) {
        this.assetNumber = assetNumber;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public long getVersion() {
        return version;
    }

    public void setVersion(long version) {
        this.version = version;
    }
}
