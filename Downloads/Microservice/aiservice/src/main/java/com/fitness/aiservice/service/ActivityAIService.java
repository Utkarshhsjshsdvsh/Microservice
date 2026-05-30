package com.fitness.aiservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitness.aiservice.model.Activity;
import com.fitness.aiservice.model.Recommendation;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
@Slf4j
@AllArgsConstructor
public class ActivityAIService {
    private final GeminiService geminiService;
    public Recommendation generateRecommendation(Activity activity){
        String prompt = createPromptForActivity(activity);
        String recommendations = geminiService.getRecommendations(prompt);
        log.info("RESPONSE FROM AI: {} ", recommendations);
        return processAIResponse(activity,recommendations);
    }

    private Recommendation processAIResponse(Activity activity, String response) {
        try{
            ObjectMapper mapper=new ObjectMapper();
            JsonNode root = mapper.readTree(response);
            String text = root
                    .path("candidates")
                    .get(0)
                    .path("content")
                    .path("parts")
                    .get(0)
                    .path("text")
                    .asText();
            JsonNode aiJson = mapper.readTree(text);
            log.info("response from clean prompt {}",aiJson.toPrettyString());
            JsonNode analysisNode = aiJson.path("analysis");
            String overall = analysisNode.path("overall").asText();
            String pace = analysisNode.path("pace").asText();
            String heartRate = analysisNode.path("heartRate").asText();
            String calories = analysisNode.path("caloriesBurned").asText();
            String combinedAnalysis =
                    "Overall: " + overall + "\n" +
                            "Pace: " + pace + "\n" +
                            "Heart Rate: " + heartRate + "\n" +
                            "Calories: " + calories;
            List<String> improvements = extractImprovements(aiJson.path("improvements"));
            List<String> suggestions = extractSuggestions(aiJson.path("suggestions"));
            List<String> safety = extractSafetyGuidelines(aiJson.path("safety"));
            return Recommendation.builder()
                    .activityId(activity.getId())
                    .userId(activity.getUserId())
                    .type(activity.getType().toString())
                    .recommendation(combinedAnalysis)
                    .improvements(improvements)
                    .suggestions(suggestions)
                    .safety(safety)
                    .build();
        }
        catch (Exception e){
        e.printStackTrace();
        return createDefaultRecommendation(activity);
        }
    }

    private Recommendation createDefaultRecommendation(Activity activity) {
        return Recommendation.builder()
                .activityId(activity.getId())
                .userId(activity.getUserId())
                .type(activity.getType().toString())
                .recommendation("unable to genearate recommendations")
                .improvements(Collections.singletonList("continue with current routine"))
                .suggestions(Collections.singletonList("continue with your usual suggestions"))
                .safety(Collections.singletonList("continue with your usual suggestions"))
                .build();
    }

    private List<String> extractSafetyGuidelines(JsonNode safetyNode) {
        List<String>safety = new ArrayList<>();
        if(safetyNode.isArray()){
            safetyNode.forEach(safe->{
                safety.add(safe.asText());
            });
        }
        return safety.isEmpty()? Collections.singletonList("follow general safety guidelines"):safety;
    }

    private List<String> extractSuggestions(JsonNode suggestionsNode) {
        List<String>suggestions = new ArrayList<>();
        if(suggestionsNode.isArray()){
            suggestionsNode.forEach(suggestion->{
                String workout = suggestion.path("workout").asText();
                String description = suggestion.path("description").asText();
                String finalstr = workout + ": "+description;
                suggestions.add(finalstr);
            });
        }
        return suggestions.isEmpty()? Collections.singletonList("no specific suggestions provided"):suggestions;
    }

    private List<String> extractImprovements(JsonNode path) {
        List<String>improvements = new ArrayList<>();
        if(path.isArray()){
            path.forEach(improvement->{
                String area = improvement.path("area").asText();
                String recommendation = improvement.path("recommendation").asText();
                String finalstr = area + ": "+recommendation;
                improvements.add(finalstr);
            });
        }
        return improvements.isEmpty()? Collections.singletonList("no specific improvements found"):improvements;
    }

    private String createPromptForActivity(Activity activity) {
        return String.format("""
        Analyze this fitness activity and provide detailed recommendations in the following EXACT JSON format:
        {
          "analysis": {
            "overall": "Overall analysis here",
            "pace": "Pace analysis here",
            "heartRate": "Heart rate analysis here",
            "caloriesBurned": "Calories analysis here"
          },
          "improvements": [
            {
              "area": "Area name",
              "recommendation": "Detailed recommendation"
            }
          ],
          "suggestions": [
            {
              "workout": "Workout name",
              "description": "Detailed workout description"
            }
          ],
          "safety": [
            "Safety point 1",
            "Safety point 2"
          ]
        }

        Analyze this activity:
        Activity Type: %s
        Duration: %d minutes
        Calories Burned: %d
        Additional Metrics: %s
        
        Provide detailed analysis focusing on performance, improvements, next workout suggestions, and safety guidelines.
        Ensure the response follows the EXACT JSON format shown above.
        """,
                activity.getType(),
                activity.getDuration(),
                activity.getCaloriesBurned(),
                activity.getAdditionalMetrics()
        );
    }
}
