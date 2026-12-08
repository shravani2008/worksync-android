package com.example.worksync.utils;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import com.example.worksync.R;
import com.example.worksync.databinding.ActivityPdfPreviewBinding;
import com.google.android.material.card.MaterialCardView;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * In-app multi-page PDF previewer using Android's native PdfRenderer
 * so users can inspect payslips and formal reports before saving or sharing.
 */
public class PdfPreviewActivity extends AppCompatActivity {

    public static final String EXTRA_PDF_PATH = "extra_pdf_path";
    public static final String EXTRA_PDF_TITLE = "extra_pdf_title";
    public static final String EXTRA_SHARE_TITLE = "extra_share_title";

    private ActivityPdfPreviewBinding binding;
    private File pdfFile;
    private String shareTitle = "Share PDF Document";
    private final List<Bitmap> renderedBitmaps = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityPdfPreviewBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        WindowInsetsHelper.applySystemBarInsets(binding.getRoot(), binding.toolbarPdfPreview);

        String path = getIntent().getStringExtra(EXTRA_PDF_PATH);
        String title = getIntent().getStringExtra(EXTRA_PDF_TITLE);
        String extraShare = getIntent().getStringExtra(EXTRA_SHARE_TITLE);
        if (extraShare != null && !extraShare.trim().isEmpty()) {
            shareTitle = extraShare;
        }

        binding.toolbarPdfPreview.setTitle(title != null && !title.trim().isEmpty() ? title : "Document Preview");
        binding.toolbarPdfPreview.setNavigationOnClickListener(v -> finish());

        if (path == null || path.trim().isEmpty()) {
            Toast.makeText(this, "PDF file not found.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        pdfFile = new File(path);
        if (!pdfFile.exists()) {
            Toast.makeText(this, "PDF file missing on storage.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        binding.btnPdfOpenExternal.setOnClickListener(v -> openExternalViewer());
        binding.btnPdfShareDownload.setOnClickListener(v -> sharePdfFile());

        renderPdfPages();
    }

    private void renderPdfPages() {
        try (ParcelFileDescriptor pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY);
             PdfRenderer renderer = new PdfRenderer(pfd)) {

            int pageCount = renderer.getPageCount();
            binding.tvPdfPageMeta.setText(String.format(Locale.ENGLISH,
                    "%s • %d page%s", pdfFile.getName(), pageCount, pageCount == 1 ? "" : "s"));

            int targetWidth = Math.max(800, getResources().getDisplayMetrics().widthPixels - 64);
            float density = getResources().getDisplayMetrics().density;

            for (int i = 0; i < pageCount; i++) {
                try (PdfRenderer.Page page = renderer.openPage(i)) {
                    float scale = (float) targetWidth / Math.max(1, page.getWidth());
                    int bmpWidth = Math.max(1, targetWidth);
                    int bmpHeight = Math.max(1, Math.round(page.getHeight() * scale));

                    Bitmap bitmap = Bitmap.createBitmap(bmpWidth, bmpHeight, Bitmap.Config.ARGB_8888);
                    bitmap.eraseColor(Color.WHITE);
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    renderedBitmaps.add(bitmap);

                    MaterialCardView card = new MaterialCardView(this);
                    LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    cardLp.bottomMargin = Math.round(14 * density);
                    card.setLayoutParams(cardLp);
                    card.setRadius(Math.round(8 * density));
                    card.setCardElevation(Math.round(2 * density));

                    ImageView iv = new ImageView(this);
                    iv.setLayoutParams(new ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                    iv.setAdjustViewBounds(true);
                    iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    iv.setImageBitmap(bitmap);

                    card.addView(iv);
                    binding.containerPdfPages.addView(card);
                }
            }
        } catch (Exception e) {
            binding.tvPdfPageMeta.setText("Preview failed: " + e.getMessage());
            Toast.makeText(this, "Unable to render PDF preview.", Toast.LENGTH_SHORT).show();
        }
    }

    private void openExternalViewer() {
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", pdfFile);
            Intent viewIntent = new Intent(Intent.ACTION_VIEW);
            viewIntent.setDataAndType(uri, "application/pdf");
            viewIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(viewIntent, "Open PDF with"));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No external PDF viewer installed.", Toast.LENGTH_LONG).show();
        }
    }

    private void sharePdfFile() {
        Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", pdfFile);
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("application/pdf");
        shareIntent.putExtra(Intent.EXTRA_STREAM, uri);
        shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(shareIntent, shareTitle));
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        for (Bitmap bmp : renderedBitmaps) {
            if (bmp != null && !bmp.isRecycled()) {
                bmp.recycle();
            }
        }
        renderedBitmaps.clear();
    }
}
