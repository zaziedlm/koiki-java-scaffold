package com.example.equipment.asset.adapter.inbound.web;

import com.example.equipment.asset.application.AssetCategory;
import com.example.equipment.asset.application.AssetFailure;
import com.example.equipment.asset.application.AssetLedger;
import com.example.equipment.asset.application.AssetOperationException;
import com.example.equipment.asset.application.AssetViews.AssetDetail;
import com.example.equipment.asset.application.AssetViews.AssetInput;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** 備品台帳 screens. */
@Controller
@RequestMapping("/assets")
class AssetController {

    private final AssetLedger ledger;

    AssetController(AssetLedger ledger) {
        this.ledger = ledger;
    }

    @ModelAttribute("categories")
    AssetCategory[] categories() {
        return AssetCategory.values();
    }

    @GetMapping
    String list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String category,
            @RequestParam(defaultValue = "false") boolean retired, @RequestParam(defaultValue = "0") int page,
            Model model) {
        model.addAttribute("q", q);
        model.addAttribute("category", category);
        model.addAttribute("retired", retired);
        model.addAttribute("assets", ledger.search(q, category, retired, page));
        return "asset/list";
    }

    @GetMapping("/new")
    String newAsset(Model model) {
        model.addAttribute("form", new AssetForm());
        return "asset/new";
    }

    @PostMapping
    String register(@Valid @ModelAttribute("form") AssetForm form, BindingResult binding, Model model,
            RedirectAttributes redirect) {
        if (binding.hasErrors()) {
            return "asset/new";
        }
        try {
            UUID id = ledger.register(form.getAssetNumber(), input(form));
            redirect.addFlashAttribute("notice", "備品を登録しました。");
            return "redirect:/assets/" + id;
        } catch (AssetOperationException exception) {
            model.addAttribute("error", message(exception.failure()));
            return "asset/new";
        }
    }

    @GetMapping("/{id}")
    String detail(@PathVariable UUID id, Model model) {
        AssetDetail asset = ledger.find(id);
        model.addAttribute("asset", asset);
        if (!model.containsAttribute("form")) {
            AssetForm form = new AssetForm();
            form.setAssetNumber(asset.assetNumber());
            form.setName(asset.name());
            form.setCategory(asset.categoryCode());
            form.setLocation(asset.location());
            String note = asset.note();
            form.setNote(note == null ? "" : note);
            form.setVersion(asset.version());
            model.addAttribute("form", form);
        }
        return "asset/detail";
    }

    @PostMapping("/{id}")
    String update(@PathVariable UUID id, @Valid @ModelAttribute("form") AssetForm form, BindingResult binding,
            Model model, RedirectAttributes redirect) {
        if (binding.hasFieldErrors("name") || binding.hasFieldErrors("category")
                || binding.hasFieldErrors("location") || binding.hasFieldErrors("note")) {
            return detail(id, model);
        }
        try {
            ledger.update(id, input(form), form.getVersion());
            redirect.addFlashAttribute("notice", "備品の情報を更新しました。");
        } catch (AssetOperationException exception) {
            rethrowNotFound(exception);
            redirect.addFlashAttribute("error", message(exception.failure()));
        }
        return "redirect:/assets/" + id;
    }

    @PostMapping("/{id}/retire")
    String retire(@PathVariable UUID id, @RequestParam long version, RedirectAttributes redirect) {
        try {
            ledger.retire(id, version);
            redirect.addFlashAttribute("notice", "備品を廃棄済みにしました。未完了の予約は取り消されました。");
        } catch (AssetOperationException exception) {
            rethrowNotFound(exception);
            redirect.addFlashAttribute("error", message(exception.failure()));
        }
        return "redirect:/assets/" + id;
    }

    @ExceptionHandler(AssetOperationException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    String notFound() {
        return "error/404";
    }

    private static void rethrowNotFound(AssetOperationException exception) {
        if (exception.failure() == AssetFailure.NOT_FOUND) {
            throw exception;
        }
    }

    private static AssetInput input(AssetForm form) {
        return new AssetInput(form.getName(), form.getCategory(), form.getLocation(), form.getNote());
    }

    private static String message(AssetFailure failure) {
        return switch (failure) {
            case INVALID_INPUT -> "入力内容を確認してください。";
            case DUPLICATE_ASSET_NUMBER -> "この資産番号は既に登録されています。";
            case NOT_FOUND -> "備品が見つかりません。";
            case CONCURRENT_MODIFICATION -> "他の操作で備品が更新されました。画面を開き直してください。";
            case ALREADY_RETIRED -> "廃棄済みの備品は変更できません。";
            case RETIRE_BLOCKED -> "貸出中のため廃棄できません。返却を記録してから廃棄してください。";
        };
    }
}
