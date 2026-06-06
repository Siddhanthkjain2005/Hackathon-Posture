#ifndef FITSENSE_EXERCISE_ANALYZER_H
#define FITSENSE_EXERCISE_ANALYZER_H

#include <array>
#include <chrono>
#include <deque>
#include <string>

namespace fitsense {

constexpr int kNumKeypoints = 17;

enum ExerciseId {
    EXERCISE_IDLE = 0,
    EXERCISE_BICEP_CURL = 1,
    EXERCISE_LATERAL_RAISE = 2,
    EXERCISE_SQUAT = 3,
    EXERCISE_NECK_TURN = 4,
    EXERCISE_UNKNOWN = 5
};

enum GoalMode {
    GOAL_STRENGTH = 0,
    GOAL_MOBILITY = 1,
    GOAL_REHAB = 2
};

enum StageId {
    STAGE_REST = 0,
    STAGE_UP = 1,
    STAGE_LEFT = 2,
    STAGE_RIGHT = 3,
    STAGE_CENTER = 4
};

enum WarningCode {
    WARNING_NONE = 0,
    WARNING_PERSON_NOT_VISIBLE = 1,
    WARNING_MULTIPLE_PEOPLE = 2,
    WARNING_LOW_CONFIDENCE = 3
};

struct Keypoint {
    float x;
    float y;
    float confidence;
};

struct AnalyzerResult {
    int exerciseId;
    int stageId;
    int repCount;
    int goodReps;
    int badReps;
    float formScore;
    float rangeOfMotionScore;
    float stabilityScore;
    float tempoScore;
    int warningCode;
    int personCount;
    int goalMode;
    std::string exerciseName;
    std::string stageName;
    std::string feedback;
};

class ExerciseAnalyzer {
public:
    ExerciseAnalyzer();

    AnalyzerResult analyze(const std::array<Keypoint, kNumKeypoints>& keypoints,
                           int personCount);
    void resetSession();
    void setGoalMode(int goalMode);
    int goalMode() const;
    void setExerciseMode(int exerciseId);
    int exerciseMode() const;

private:
    struct Point {
        float x;
        float y;
        float confidence;
    };

    struct ExerciseState {
        int stage;
        int reps;
        int goodReps;
        int badReps;
        float minAngle;
        float maxAngle;
        float maxDrift;
        float maxDeviation;
        float lastFormScore;
        float lastRomScore;
        float lastStabilityScore;
        float lastTempoScore;
        std::string lastFeedback;
        std::string commonMistake;
        int commonMistakeCount;
        std::chrono::steady_clock::time_point phaseStartedAt;
        std::chrono::steady_clock::time_point lastRepAt;
        std::deque<Point> stabilityPoints;
    };

    struct SideChoice {
        bool rightSide;
        float visibility;
    };

    std::array<Point, kNumKeypoints> smooth(
            const std::array<Keypoint, kNumKeypoints>& keypoints);
    ExerciseState& stateFor(int exerciseId);
    int detectExercise(const std::array<Point, kNumKeypoints>& points);
    int smoothExerciseLabel(int candidate);
    AnalyzerResult makeBaseResult(int exerciseId, const ExerciseState& state,
                                  int personCount, int warningCode,
                                  const std::string& feedback) const;

    AnalyzerResult analyzeCurl(const std::array<Point, kNumKeypoints>& points,
                               int personCount, int warningCode);
    AnalyzerResult analyzeLateralRaise(const std::array<Point, kNumKeypoints>& points,
                                       int personCount, int warningCode);
    AnalyzerResult analyzeSquat(const std::array<Point, kNumKeypoints>& points,
                                int personCount, int warningCode);
    AnalyzerResult analyzeNeckTurn(const std::array<Point, kNumKeypoints>& points,
                                   int personCount, int warningCode);

    SideChoice chooseSide(const std::array<Point, kNumKeypoints>& points,
                          int leftA, int leftB, int leftC,
                          int rightA, int rightB, int rightC) const;
    float angle(const Point& a, const Point& b, const Point& c) const;
    float distance(const Point& a, const Point& b) const;
    bool visible(const Point& point) const;
    float visibilityScore(const Point& point) const;
    void startPhase(ExerciseState& state, int stage);
    void completeRep(ExerciseState& state, bool good, float romScore,
                     float stabilityScore, const std::string& mistake,
                     const std::string& goodFeedback);
    float tempoScore(const ExerciseState& state,
                     std::chrono::steady_clock::time_point now) const;
    float clamp(float value, float low, float high) const;
    std::string exerciseName(int exerciseId) const;
    std::string stageName(int stageId) const;
    std::string goalPrefix() const;
    ExerciseState makeState(int initialStage) const;

    std::array<std::deque<Point>, kNumKeypoints> keypointHistory_;
    std::deque<int> exerciseHistory_;
    ExerciseState curlState_;
    ExerciseState lateralState_;
    ExerciseState squatState_;
    ExerciseState neckState_;
    int lastExerciseId_;
    int forcedExerciseId_;
    int goalMode_;
};

}  // namespace fitsense

#endif  // FITSENSE_EXERCISE_ANALYZER_H
