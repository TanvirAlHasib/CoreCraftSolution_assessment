package com.stardust.fieldsales.ui.manager;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.textfield.TextInputEditText;
import com.stardust.fieldsales.R;
import com.stardust.fieldsales.data.local.Product;
import com.stardust.fieldsales.data.remote.FirebaseRepository;
import com.stardust.fieldsales.databinding.ActivityManagerCatalogBinding;
import com.stardust.fieldsales.util.UiUtil;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Manager screen to add, edit, or delete products and prices in Firestore.
 *
 * <p>When a rep is offline during these edits, {@link com.stardust.fieldsales.sync.SyncWorker}
 * pulls the updated catalog as soon as the rep regains connectivity and notifies them.
 */
public class ManagerCatalogActivity extends AppCompatActivity {

    private ActivityManagerCatalogBinding binding;
    private ManagerProductAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());

        binding = ActivityManagerCatalogBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        UiUtil.applySystemBarInsets(binding.managerCatalogRoot);

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnAddProduct.setOnClickListener(v -> showProductDialog(null));

        adapter = new ManagerProductAdapter(this::showProductDialog);
        binding.rvProducts.setLayoutManager(new LinearLayoutManager(this));
        binding.rvProducts.setAdapter(adapter);

        binding.swipeRefresh.setOnRefreshListener(this::loadProducts);
        loadProducts();
    }

    private void loadProducts() {
        binding.swipeRefresh.setRefreshing(true);
        binding.tvErrorBanner.setVisibility(View.GONE);

        FirebaseRepository.fetchProductsFromServer(this,
                new FirebaseRepository.Callback<List<Product>>() {
                    @Override
                    public void onSuccess(List<Product> result) {
                        if (isFinishing() || isDestroyed()) return;
                        binding.swipeRefresh.setRefreshing(false);
                        adapter.submit(result);

                        boolean empty = result.isEmpty();
                        binding.tvEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
                        binding.rvProducts.setVisibility(empty ? View.GONE : View.VISIBLE);
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed()) return;
                        binding.swipeRefresh.setRefreshing(false);
                        binding.tvErrorBanner.setText("Error loading products: " + message);
                        binding.tvErrorBanner.setVisibility(View.VISIBLE);
                    }
                });
    }

    private void showProductDialog(Product existing) {
        boolean isEdit = existing != null;
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_edit_product, null);
        TextInputEditText etName = dialogView.findViewById(R.id.etName);
        TextInputEditText etUnit = dialogView.findViewById(R.id.etUnit);
        TextInputEditText etPriceBdt = dialogView.findViewById(R.id.etPriceBdt);

        if (isEdit) {
            etName.setText(existing.name);
            etUnit.setText(existing.unit);
            etPriceBdt.setText(String.format(Locale.US, "%.2f", existing.priceMinor / 100.0));
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(isEdit ? "Update Product / Price" : "Add New Product")
                .setView(dialogView)
                .setPositiveButton("Save", null)
                .setNegativeButton("Cancel", null);

        if (isEdit) {
            builder.setNeutralButton("Delete", (d, w) -> confirmDelete(existing));
        }

        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String name = textOf(etName);
                    String unit = textOf(etUnit);
                    String priceStr = textOf(etPriceBdt);

                    if (name.isEmpty()) {
                        etName.setError("Name required");
                        return;
                    }
                    double priceMajor;
                    try {
                        priceMajor = Double.parseDouble(priceStr);
                        if (priceMajor < 0) throw new NumberFormatException();
                    } catch (NumberFormatException ex) {
                        etPriceBdt.setError("Enter valid price");
                        return;
                    }

                    Product target = new Product();
                    target.id = isEdit ? existing.id : "prod_" + UUID.randomUUID().toString().substring(0, 8);
                    target.name = name;
                    target.unit = unit;
                    target.priceMinor = Math.round(priceMajor * 100.0);

                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                    FirebaseRepository.saveProductOnServer(this, target,
                            new FirebaseRepository.Callback<Void>() {
                                @Override
                                public void onSuccess(Void result) {
                                    if (isFinishing() || isDestroyed()) return;
                                    dialog.dismiss();
                                    Toast.makeText(ManagerCatalogActivity.this,
                                            isEdit ? "Product updated" : "Product added",
                                            Toast.LENGTH_SHORT).show();
                                    loadProducts();
                                }

                                @Override
                                public void onError(String message) {
                                    if (isFinishing() || isDestroyed()) return;
                                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                                    Toast.makeText(ManagerCatalogActivity.this,
                                            "Save failed: " + message, Toast.LENGTH_LONG).show();
                                }
                            });
                }));
        dialog.show();
    }

    private void confirmDelete(Product product) {
        new AlertDialog.Builder(this)
                .setTitle("Delete " + product.name + "?")
                .setMessage("Removing this product from Firestore will also remove it from reps' local catalogs when they sync.")
                .setPositiveButton("Delete", (d, w) ->
                        FirebaseRepository.deleteProductOnServer(this, product.id,
                                new FirebaseRepository.Callback<Void>() {
                                    @Override
                                    public void onSuccess(Void result) {
                                        if (isFinishing() || isDestroyed()) return;
                                        Toast.makeText(ManagerCatalogActivity.this,
                                                "Product deleted", Toast.LENGTH_SHORT).show();
                                        loadProducts();
                                    }

                                    @Override
                                    public void onError(String message) {
                                        if (isFinishing() || isDestroyed()) return;
                                        Toast.makeText(ManagerCatalogActivity.this,
                                                "Delete failed: " + message, Toast.LENGTH_LONG).show();
                                    }
                                }))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static String textOf(TextInputEditText et) {
        return et.getText() == null ? "" : et.getText().toString().trim();
    }
}
