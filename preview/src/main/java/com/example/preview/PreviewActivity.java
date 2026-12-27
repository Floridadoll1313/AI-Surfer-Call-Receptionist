package com.example.preview;
import android.app.Activity;
import android.os.Bundle;
import android.widget.*;
import com.example.VerifiedOfferQuotes;
public final class PreviewActivity extends Activity {
  @Override public void onCreate(Bundle state) {
    super.onCreate(state);
    LinearLayout body = new LinearLayout(this);
    body.setOrientation(LinearLayout.VERTICAL);
    body.setPadding(24,24,24,24);
    TextView title = new TextView(this);
    title.setText("Kai Preview - offline quote sandbox. Fictional questions only.");
    title.setTextSize(22);
    EditText question = new EditText(this);
    question.setHint("Ask about an AI SURFER offer");
    question.setSaveEnabled(false);
    TextView answer = new TextView(this);
    answer.setText(VerifiedOfferQuotes.summary());
    Button test = new Button(this);
    test.setText("Test quote");
    test.setOnClickListener(v -> {
      String reply = VerifiedOfferQuotes.answer(question.getText().toString());
      answer.setText(reply == null ? "No verified quote. Consult the official website separately." : reply);
    });
    body.addView(title); body.addView(question); body.addView(test); body.addView(answer);
    ScrollView scroll = new ScrollView(this); scroll.addView(body); setContentView(scroll);
  }
}
