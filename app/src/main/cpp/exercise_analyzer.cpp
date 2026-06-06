#include "exercise_analyzer.h"

#include <algorithm>
#include <cmath>
#include <map>

namespace fitsense {
namespace {

constexpr int NOSE = 0;
constexpr int LEFT_EYE = 1;
constexpr int RIGHT_EYE = 2;
constexpr int LEFT_EAR = 3;
constexpr int RIGHT_EAR = 4;
constexpr int LEFT_SHOULDER = 5;
constexpr int RIGHT_SHOULDER = 6;
constexpr int LEFT_ELBOW = 7;
constexpr int RIGHT_ELBOW = 8;
constexpr int LEFT_WRIST = 9;
constexpr int RIGHT_WRIST = 10;
constexpr int LEFT_HIP = 11;
constexpr int RIGHT_HIP = 12;
constexpr int LEFT_KNEE = 13;
constexpr int RIGHT_KNEE = 14;
constexpr int LEFT_ANKLE = 15;
constexpr int RIGHT_ANKLE = 16;

constexpr float kConfidenceThreshold = 0.45f;
constexpr int kSmoothingFrames = 5;
constexpr int kExerciseVoteFrames = 7;
constexpr int kDebounceMs = 450;

}  // namespace

ExerciseAnalyzer::ExerciseAnalyzer()
        : curlState_(makeState(STAGE_REST)),
          lateralState_(makeState(STAGE_REST)),
          squatState_(makeState(STAGE_UP)),
          neckState_(makeState(STAGE_CENTER)),
          lastExerciseId_(EXERCISE_IDLE),
          forcedExerciseId_(EXERCISE_IDLE),
          goalMode_(GOAL_REHAB) {}

void ExerciseAnalyzer::resetSession() {
    keypointHistory_ = {};
    exerciseHistory_.clear();
    curlState_ = makeState(STAGE_REST);
    lateralState_ = makeState(STAGE_REST);
    squatState_ = makeState(STAGE_UP);
    neckState_ = makeState(STAGE_CENTER);
    lastExerciseId_ = EXERCISE_IDLE;
    exerciseHistory_.clear();
}

ExerciseAnalyzer::ExerciseState ExerciseAnalyzer::makeState(int initialStage) const {
    ExerciseState state{};
    state.stage = initialStage;
    state.reps = 0;
    state.goodReps = 0;
    state.badReps = 0;
    state.minAngle = 999.0f;
    state.maxAngle = -999.0f;
    state.maxDrift = 0.0f;
    state.maxDeviation = 0.0f;
    state.lastFormScore = 0.0f;
    state.lastRomScore = 0.0f;
    state.lastStabilityScore = 100.0f;
    state.lastTempoScore = 100.0f;
    state.lastFeedback = "Stand centered";
    state.commonMistake = "None";
    state.commonMistakeCount = 0;
    state.phaseStartedAt = std::chrono::steady_clock::now();
    state.lastRepAt = state.phaseStartedAt - std::chrono::milliseconds(kDebounceMs);
    return state;
}

void ExerciseAnalyzer::setGoalMode(int goalMode) {
    if (goalMode < GOAL_STRENGTH || goalMode > GOAL_REHAB) {
        goalMode_ = GOAL_REHAB;
    } else {
        goalMode_ = goalMode;
    }
}

int ExerciseAnalyzer::goalMode() const {
    return goalMode_;
}

void ExerciseAnalyzer::setExerciseMode(int exerciseId) {
    if (exerciseId < EXERCISE_IDLE || exerciseId > EXERCISE_NECK_TURN) {
        forcedExerciseId_ = EXERCISE_IDLE;
    } else {
        forcedExerciseId_ = exerciseId;
    }
    exerciseHistory_.clear();
    lastExerciseId_ = forcedExerciseId_;
}

int ExerciseAnalyzer::exerciseMode() const {
    return forcedExerciseId_;
}

AnalyzerResult ExerciseAnalyzer::analyze(
        const std::array<Keypoint, kNumKeypoints>& keypoints,
        int personCount) {
    if (personCount <= 0) {
        AnalyzerResult result = makeBaseResult(
                EXERCISE_IDLE, curlState_, personCount,
                WARNING_PERSON_NOT_VISIBLE, "Person not visible");
        result.formScore = 0.0f;
        return result;
    }

    std::array<Point, kNumKeypoints> points = smooth(keypoints);
    int warning = personCount > 1 ? WARNING_MULTIPLE_PEOPLE : WARNING_NONE;

    if (!visible(points[NOSE]) &&
        (visibilityScore(points[LEFT_SHOULDER]) + visibilityScore(points[RIGHT_SHOULDER])) < 1.0f) {
        AnalyzerResult result = makeBaseResult(
                EXERCISE_IDLE, curlState_, personCount,
                WARNING_LOW_CONFIDENCE, "Stand centered");
        result.formScore = 0.0f;
        return result;
    }

    int exerciseId = forcedExerciseId_ == EXERCISE_IDLE
            ? smoothExerciseLabel(detectExercise(points))
            : forcedExerciseId_;
    lastExerciseId_ = exerciseId;

    switch (exerciseId) {
        case EXERCISE_BICEP_CURL:
            return analyzeCurl(points, personCount, warning);
        case EXERCISE_LATERAL_RAISE:
            return analyzeLateralRaise(points, personCount, warning);
        case EXERCISE_SQUAT:
            return analyzeSquat(points, personCount, warning);
        case EXERCISE_NECK_TURN:
            return analyzeNeckTurn(points, personCount, warning);
        default:
            return makeBaseResult(EXERCISE_IDLE, curlState_, personCount, warning,
                                  warning == WARNING_MULTIPLE_PEOPLE
                                          ? "Multiple people detected"
                                          : "Stand centered");
    }
}

std::array<ExerciseAnalyzer::Point, kNumKeypoints> ExerciseAnalyzer::smooth(
        const std::array<Keypoint, kNumKeypoints>& keypoints) {
    std::array<Point, kNumKeypoints> smoothed{};

    for (int i = 0; i < kNumKeypoints; ++i) {
        Point incoming{keypoints[i].x, keypoints[i].y, keypoints[i].confidence};
        if (visible(incoming)) {
            keypointHistory_[i].push_back(incoming);
            while (keypointHistory_[i].size() > kSmoothingFrames) {
                keypointHistory_[i].pop_front();
            }
        }

        if (keypointHistory_[i].empty()) {
            smoothed[i] = Point{0.0f, 0.0f, 0.0f};
            continue;
        }

        float x = 0.0f;
        float y = 0.0f;
        float confidence = 0.0f;
        for (const Point& point : keypointHistory_[i]) {
            x += point.x;
            y += point.y;
            confidence += point.confidence;
        }
        const float count = static_cast<float>(keypointHistory_[i].size());
        smoothed[i] = Point{x / count, y / count, confidence / count};
    }

    return smoothed;
}

ExerciseAnalyzer::ExerciseState& ExerciseAnalyzer::stateFor(int exerciseId) {
    if (exerciseId == EXERCISE_LATERAL_RAISE) {
        return lateralState_;
    }
    if (exerciseId == EXERCISE_SQUAT) {
        return squatState_;
    }
    if (exerciseId == EXERCISE_NECK_TURN) {
        return neckState_;
    }
    return curlState_;
}

int ExerciseAnalyzer::detectExercise(const std::array<Point, kNumKeypoints>& points) {
    float bestScore = 0.0f;
    int bestExercise = EXERCISE_IDLE;
    float shoulderWidth = 1.0f;
    if (visible(points[LEFT_SHOULDER]) && visible(points[RIGHT_SHOULDER])) {
        shoulderWidth = std::max(1.0f, distance(points[LEFT_SHOULDER], points[RIGHT_SHOULDER]));
    }

    SideChoice curlSide = chooseSide(points, LEFT_SHOULDER, LEFT_ELBOW, LEFT_WRIST,
                                     RIGHT_SHOULDER, RIGHT_ELBOW, RIGHT_WRIST);
    if (curlSide.visibility >= 2.05f) {
        const Point& shoulder = curlSide.rightSide ? points[RIGHT_SHOULDER] : points[LEFT_SHOULDER];
        const Point& elbow = curlSide.rightSide ? points[RIGHT_ELBOW] : points[LEFT_ELBOW];
        const Point& wrist = curlSide.rightSide ? points[RIGHT_WRIST] : points[LEFT_WRIST];
        float elbowAngle = angle(shoulder, elbow, wrist);
        float wristLift = clamp(((elbow.y - wrist.y) / shoulderWidth) * 70.0f, 0.0f, 70.0f);
        float wristToShoulder = distance(wrist, shoulder) / shoulderWidth;
        float wristNearShoulder = clamp((1.65f - wristToShoulder) * 45.0f, 0.0f, 55.0f);
        float score = curlSide.visibility * 18.0f +
                      clamp(168.0f - elbowAngle, 0.0f, 120.0f) +
                      wristLift + wristNearShoulder;
        if ((elbowAngle < 166.0f || wrist.y < elbow.y) && score > bestScore) {
            bestScore = score;
            bestExercise = EXERCISE_BICEP_CURL;
        }
    }

    SideChoice lateralSide = chooseSide(points, LEFT_HIP, LEFT_SHOULDER, LEFT_ELBOW,
                                        RIGHT_HIP, RIGHT_SHOULDER, RIGHT_ELBOW);
    if (lateralSide.visibility >= 2.05f) {
        const Point& hip = lateralSide.rightSide ? points[RIGHT_HIP] : points[LEFT_HIP];
        const Point& shoulder = lateralSide.rightSide ? points[RIGHT_SHOULDER] : points[LEFT_SHOULDER];
        const Point& elbow = lateralSide.rightSide ? points[RIGHT_ELBOW] : points[LEFT_ELBOW];
        float raiseAngle = angle(hip, shoulder, elbow);
        float score = lateralSide.visibility * 20.0f + raiseAngle;
        if (raiseAngle > 32.0f && score > bestScore) {
            bestScore = score;
            bestExercise = EXERCISE_LATERAL_RAISE;
        }
    }

    SideChoice squatSide = chooseSide(points, LEFT_HIP, LEFT_KNEE, LEFT_ANKLE,
                                      RIGHT_HIP, RIGHT_KNEE, RIGHT_ANKLE);
    if (squatSide.visibility >= 2.05f) {
        const Point& hip = squatSide.rightSide ? points[RIGHT_HIP] : points[LEFT_HIP];
        const Point& knee = squatSide.rightSide ? points[RIGHT_KNEE] : points[LEFT_KNEE];
        const Point& ankle = squatSide.rightSide ? points[RIGHT_ANKLE] : points[LEFT_ANKLE];
        float kneeAngle = angle(hip, knee, ankle);
        float score = squatSide.visibility * 20.0f + clamp(170.0f - kneeAngle, 0.0f, 120.0f);
        if (kneeAngle < 158.0f && score > bestScore) {
            bestScore = score;
            bestExercise = EXERCISE_SQUAT;
        }
    }

    if (visible(points[NOSE]) && visible(points[LEFT_SHOULDER]) && visible(points[RIGHT_SHOULDER])) {
        float centerX = (points[LEFT_SHOULDER].x + points[RIGHT_SHOULDER].x) * 0.5f;
        float headX = points[NOSE].x;
        int headVotes = 1;
        if (visible(points[LEFT_EYE]) && visible(points[RIGHT_EYE])) {
            headX += (points[LEFT_EYE].x + points[RIGHT_EYE].x) * 0.5f;
            headVotes += 1;
        }
        if (visible(points[LEFT_EAR]) && visible(points[RIGHT_EAR])) {
            headX += (points[LEFT_EAR].x + points[RIGHT_EAR].x) * 0.5f;
            headVotes += 1;
        }
        headX /= static_cast<float>(headVotes);

        float deviation = std::fabs(headX - centerX) / shoulderWidth;
        float noseDeviation = std::fabs(points[NOSE].x - centerX) / shoulderWidth;
        float score = 50.0f + deviation * 260.0f + noseDeviation * 120.0f;
        if ((deviation > 0.075f || noseDeviation > 0.095f) && score > bestScore) {
            bestScore = score;
            bestExercise = EXERCISE_NECK_TURN;
        }
    }

    return bestScore < 48.0f ? EXERCISE_IDLE : bestExercise;
}

int ExerciseAnalyzer::smoothExerciseLabel(int candidate) {
    exerciseHistory_.push_back(candidate);
    while (exerciseHistory_.size() > kExerciseVoteFrames) {
        exerciseHistory_.pop_front();
    }

    std::map<int, int> counts;
    for (int exerciseId : exerciseHistory_) {
        counts[exerciseId] += 1;
    }

    int bestExercise = EXERCISE_IDLE;
    int bestCount = 0;
    for (const auto& entry : counts) {
        if (entry.first != EXERCISE_IDLE && entry.second > bestCount) {
            bestExercise = entry.first;
            bestCount = entry.second;
        }
    }

    if (bestCount >= 2) {
        return bestExercise;
    }

    if (candidate != EXERCISE_IDLE) {
        return candidate;
    }

    if (lastExerciseId_ != EXERCISE_IDLE) {
        const ExerciseState& state = stateFor(lastExerciseId_);
        if (state.stage != STAGE_REST && state.stage != STAGE_CENTER) {
            return lastExerciseId_;
        }
    }

    return bestExercise;
}

AnalyzerResult ExerciseAnalyzer::analyzeCurl(
        const std::array<Point, kNumKeypoints>& points,
        int personCount,
        int warningCode) {
    ExerciseState& state = curlState_;
    SideChoice side = chooseSide(points, LEFT_SHOULDER, LEFT_ELBOW, LEFT_WRIST,
                                 RIGHT_SHOULDER, RIGHT_ELBOW, RIGHT_WRIST);
    if (side.visibility < 2.0f) {
        return makeBaseResult(EXERCISE_BICEP_CURL, state, personCount,
                              WARNING_LOW_CONFIDENCE, "Stand centered");
    }

    const Point& shoulder = side.rightSide ? points[RIGHT_SHOULDER] : points[LEFT_SHOULDER];
    const Point& elbow = side.rightSide ? points[RIGHT_ELBOW] : points[LEFT_ELBOW];
    const Point& wrist = side.rightSide ? points[RIGHT_WRIST] : points[LEFT_WRIST];
    const float elbowAngle = angle(shoulder, elbow, wrist);
    state.minAngle = std::min(state.minAngle, elbowAngle);
    state.maxAngle = std::max(state.maxAngle, elbowAngle);
    state.stabilityPoints.push_back(elbow);
    while (state.stabilityPoints.size() > 20) {
        state.stabilityPoints.pop_front();
    }

    float armLength = std::max(1.0f, distance(shoulder, wrist));
    float drift = 0.0f;
    for (const Point& point : state.stabilityPoints) {
        drift = std::max(drift, distance(point, elbow) / armLength);
    }
    state.maxDrift = std::max(state.maxDrift, drift);

    const float upThreshold = goalMode_ == GOAL_REHAB ? 105.0f : 98.0f;
    const float downThreshold = goalMode_ == GOAL_REHAB ? 132.0f : 138.0f;
    const auto now = std::chrono::steady_clock::now();

    std::string feedback = "Curl with a steady elbow";
    if (state.maxDrift > (goalMode_ == GOAL_REHAB ? 0.18f : 0.22f)) {
        feedback = "Keep elbow stable";
    } else if (elbowAngle > 125.0f && state.stage == STAGE_REST) {
        feedback = "Curl up";
    } else if (elbowAngle < 105.0f) {
        feedback = goalMode_ == GOAL_REHAB ? "Hold control" : "Lower slowly";
    }

    if (state.stage == STAGE_REST && elbowAngle < upThreshold) {
        startPhase(state, STAGE_UP);
        feedback = "Lower slowly";
    } else if (state.stage == STAGE_UP && elbowAngle > downThreshold &&
               std::chrono::duration_cast<std::chrono::milliseconds>(now - state.lastRepAt).count() > kDebounceMs) {
        float romScore = clamp(((state.maxAngle - state.minAngle) / 70.0f) * 100.0f, 0.0f, 100.0f);
        float stabilityScore = clamp(100.0f - state.maxDrift * 260.0f, 0.0f, 100.0f);
        bool good = state.minAngle < 110.0f && state.maxAngle > 125.0f &&
                    stabilityScore > (goalMode_ == GOAL_REHAB ? 55.0f : 50.0f);
        std::string mistake = "Incomplete range";
        if (stabilityScore < 70.0f) {
            mistake = "Elbow drift";
        }
        completeRep(state, good, romScore, stabilityScore, mistake,
                    goalMode_ == GOAL_REHAB ? "Controlled good rep" : "Good rep");
        feedback = state.lastFeedback;
    }

    AnalyzerResult result = makeBaseResult(EXERCISE_BICEP_CURL, state, personCount,
                                           warningCode, feedback);
    return result;
}

AnalyzerResult ExerciseAnalyzer::analyzeLateralRaise(
        const std::array<Point, kNumKeypoints>& points,
        int personCount,
        int warningCode) {
    ExerciseState& state = lateralState_;
    SideChoice side = chooseSide(points, LEFT_HIP, LEFT_SHOULDER, LEFT_ELBOW,
                                 RIGHT_HIP, RIGHT_SHOULDER, RIGHT_ELBOW);
    if (side.visibility < 2.2f) {
        return makeBaseResult(EXERCISE_LATERAL_RAISE, state, personCount,
                              WARNING_LOW_CONFIDENCE, "Stand centered");
    }

    const Point& hip = side.rightSide ? points[RIGHT_HIP] : points[LEFT_HIP];
    const Point& shoulder = side.rightSide ? points[RIGHT_SHOULDER] : points[LEFT_SHOULDER];
    const Point& elbow = side.rightSide ? points[RIGHT_ELBOW] : points[LEFT_ELBOW];
    const Point& wrist = side.rightSide ? points[RIGHT_WRIST] : points[LEFT_WRIST];

    const float raiseAngle = angle(hip, shoulder, elbow);
    const float armAngle = angle(shoulder, elbow, wrist);
    state.minAngle = std::min(state.minAngle, raiseAngle);
    state.maxAngle = std::max(state.maxAngle, raiseAngle);

    const float upThreshold = goalMode_ == GOAL_REHAB ? 82.0f : 75.0f;
    const float downThreshold = goalMode_ == GOAL_REHAB ? 25.0f : 32.0f;
    const auto now = std::chrono::steady_clock::now();

    std::string feedback = "Raise to shoulder height";
    if (armAngle < 150.0f) {
        feedback = "Keep arm straight";
    } else if (raiseAngle > 90.0f && goalMode_ == GOAL_REHAB) {
        feedback = "Do not over-raise";
    } else if (raiseAngle > 75.0f) {
        feedback = "Lower slowly";
    }

    if (state.stage == STAGE_REST && raiseAngle > upThreshold) {
        startPhase(state, STAGE_UP);
        feedback = "Lower slowly";
    } else if (state.stage == STAGE_UP && raiseAngle < downThreshold &&
               std::chrono::duration_cast<std::chrono::milliseconds>(now - state.lastRepAt).count() > kDebounceMs) {
        float romScore = clamp(((state.maxAngle - state.minAngle) / 75.0f) * 100.0f, 0.0f, 100.0f);
        float stabilityScore = armAngle >= 150.0f ? 100.0f : clamp((armAngle / 150.0f) * 100.0f, 0.0f, 100.0f);
        bool good = state.maxAngle > 80.0f && state.minAngle < 35.0f &&
                    armAngle > (goalMode_ == GOAL_REHAB ? 158.0f : 150.0f);
        std::string mistake = armAngle < 150.0f ? "Bent arm" : "Incomplete range";
        completeRep(state, good, romScore, stabilityScore, mistake,
                    goalMode_ == GOAL_REHAB ? "Safe controlled rep" : "Good rep");
        feedback = state.lastFeedback;
    }

    return makeBaseResult(EXERCISE_LATERAL_RAISE, state, personCount,
                          warningCode, feedback);
}

AnalyzerResult ExerciseAnalyzer::analyzeSquat(
        const std::array<Point, kNumKeypoints>& points,
        int personCount,
        int warningCode) {
    ExerciseState& state = squatState_;
    SideChoice side = chooseSide(points, LEFT_HIP, LEFT_KNEE, LEFT_ANKLE,
                                 RIGHT_HIP, RIGHT_KNEE, RIGHT_ANKLE);
    if (side.visibility < 2.2f) {
        return makeBaseResult(EXERCISE_SQUAT, state, personCount,
                              WARNING_LOW_CONFIDENCE, "Stand centered");
    }

    const Point& hip = side.rightSide ? points[RIGHT_HIP] : points[LEFT_HIP];
    const Point& knee = side.rightSide ? points[RIGHT_KNEE] : points[LEFT_KNEE];
    const Point& ankle = side.rightSide ? points[RIGHT_ANKLE] : points[LEFT_ANKLE];
    const float kneeAngle = angle(hip, knee, ankle);
    state.minAngle = std::min(state.minAngle, kneeAngle);
    state.maxAngle = std::max(state.maxAngle, kneeAngle);

    const float downThreshold = goalMode_ == GOAL_REHAB ? 100.0f : 92.0f;
    const float upThreshold = 158.0f;
    const auto now = std::chrono::steady_clock::now();

    std::string feedback = kneeAngle > 115.0f ? "Go deeper" : "Drive up";
    if (goalMode_ == GOAL_REHAB && kneeAngle < 75.0f) {
        feedback = "Keep it shallow";
    }

    if (state.stage == STAGE_UP && kneeAngle < downThreshold) {
        startPhase(state, STAGE_REST);
        feedback = "Drive up";
    } else if (state.stage == STAGE_REST && kneeAngle > upThreshold &&
               std::chrono::duration_cast<std::chrono::milliseconds>(now - state.lastRepAt).count() > kDebounceMs) {
        float targetDepth = goalMode_ == GOAL_REHAB ? 105.0f : 90.0f;
        float romScore = clamp(((170.0f - state.minAngle) / (170.0f - targetDepth)) * 100.0f, 0.0f, 100.0f);
        float stabilityScore = 100.0f;
        bool good = state.minAngle < targetDepth && state.maxAngle > 150.0f;
        completeRep(state, good, romScore, stabilityScore, "Not deep enough",
                    goalMode_ == GOAL_REHAB ? "Safe good squat" : "Good rep");
        state.stage = STAGE_UP;
        feedback = state.lastFeedback;
    }

    return makeBaseResult(EXERCISE_SQUAT, state, personCount, warningCode, feedback);
}

AnalyzerResult ExerciseAnalyzer::analyzeNeckTurn(
        const std::array<Point, kNumKeypoints>& points,
        int personCount,
        int warningCode) {
    ExerciseState& state = neckState_;
    if (!visible(points[NOSE]) || !visible(points[LEFT_SHOULDER]) || !visible(points[RIGHT_SHOULDER])) {
        return makeBaseResult(EXERCISE_NECK_TURN, state, personCount,
                              WARNING_LOW_CONFIDENCE, "Stand centered");
    }

    float shoulderWidth = std::max(1.0f, distance(points[LEFT_SHOULDER], points[RIGHT_SHOULDER]));
    float centerX = (points[LEFT_SHOULDER].x + points[RIGHT_SHOULDER].x) * 0.5f;
    float headX = points[NOSE].x;
    int headVotes = 1;
    if (visible(points[LEFT_EYE]) && visible(points[RIGHT_EYE])) {
        headX += (points[LEFT_EYE].x + points[RIGHT_EYE].x) * 0.5f;
        headVotes += 1;
    }
    if (visible(points[LEFT_EAR]) && visible(points[RIGHT_EAR])) {
        headX += (points[LEFT_EAR].x + points[RIGHT_EAR].x) * 0.5f;
        headVotes += 1;
    }
    headX /= static_cast<float>(headVotes);

    float deviation = (headX - centerX) / shoulderWidth;
    float noseDeviation = (points[NOSE].x - centerX) / shoulderWidth;
    float turnAmount = std::max(std::fabs(deviation), std::fabs(noseDeviation) * 0.85f);
    float direction = std::fabs(deviation) >= std::fabs(noseDeviation) * 0.85f
            ? deviation
            : noseDeviation;
    state.maxDeviation = std::max(state.maxDeviation, turnAmount);
    const auto now = std::chrono::steady_clock::now();
    const float turnThreshold = goalMode_ == GOAL_REHAB ? 0.075f : 0.09f;
    const float centerThreshold = 0.055f;

    std::string feedback = "Turn gently";
    if (state.stage == STAGE_CENTER && direction > turnThreshold) {
        startPhase(state, STAGE_RIGHT);
        feedback = "Return to center";
    } else if (state.stage == STAGE_CENTER && direction < -turnThreshold) {
        startPhase(state, STAGE_LEFT);
        feedback = "Return to center";
    } else if ((state.stage == STAGE_LEFT || state.stage == STAGE_RIGHT) &&
               turnAmount < centerThreshold &&
               std::chrono::duration_cast<std::chrono::milliseconds>(now - state.lastRepAt).count() > kDebounceMs) {
        float romScore = clamp((state.maxDeviation / turnThreshold) * 100.0f, 0.0f, 100.0f);
        bool good = state.maxDeviation > turnThreshold;
        completeRep(state, good, romScore, 100.0f, "Limited rotation",
                    goalMode_ == GOAL_REHAB ? "Controlled mobility rep" : "Good rep");
        state.stage = STAGE_CENTER;
        feedback = state.lastFeedback;
    } else if (state.stage == STAGE_LEFT || state.stage == STAGE_RIGHT) {
        feedback = "Return to center";
    }

    return makeBaseResult(EXERCISE_NECK_TURN, state, personCount, warningCode, feedback);
}

ExerciseAnalyzer::SideChoice ExerciseAnalyzer::chooseSide(
        const std::array<Point, kNumKeypoints>& points,
        int leftA, int leftB, int leftC,
        int rightA, int rightB, int rightC) const {
    float leftScore = visibilityScore(points[leftA]) +
                      visibilityScore(points[leftB]) +
                      visibilityScore(points[leftC]);
    float rightScore = visibilityScore(points[rightA]) +
                       visibilityScore(points[rightB]) +
                       visibilityScore(points[rightC]);
    return SideChoice{rightScore > leftScore, std::max(leftScore, rightScore)};
}

float ExerciseAnalyzer::angle(const Point& a, const Point& b, const Point& c) const {
    if (!visible(a) || !visible(b) || !visible(c)) {
        return 0.0f;
    }

    const float bax = a.x - b.x;
    const float bay = a.y - b.y;
    const float bcx = c.x - b.x;
    const float bcy = c.y - b.y;
    const float normBa = std::sqrt(bax * bax + bay * bay);
    const float normBc = std::sqrt(bcx * bcx + bcy * bcy);
    if (normBa <= 0.001f || normBc <= 0.001f) {
        return 0.0f;
    }

    float cosine = (bax * bcx + bay * bcy) / (normBa * normBc);
    cosine = clamp(cosine, -1.0f, 1.0f);
    return std::acos(cosine) * 180.0f / 3.14159265f;
}

float ExerciseAnalyzer::distance(const Point& a, const Point& b) const {
    const float dx = a.x - b.x;
    const float dy = a.y - b.y;
    return std::sqrt(dx * dx + dy * dy);
}

bool ExerciseAnalyzer::visible(const Point& point) const {
    return point.confidence >= kConfidenceThreshold && (std::fabs(point.x) > 0.001f || std::fabs(point.y) > 0.001f);
}

float ExerciseAnalyzer::visibilityScore(const Point& point) const {
    return visible(point) ? 1.0f : 0.0f;
}

void ExerciseAnalyzer::startPhase(ExerciseState& state, int stage) {
    state.stage = stage;
    state.minAngle = 999.0f;
    state.maxAngle = -999.0f;
    state.maxDrift = 0.0f;
    state.maxDeviation = 0.0f;
    state.stabilityPoints.clear();
    state.phaseStartedAt = std::chrono::steady_clock::now();
}

void ExerciseAnalyzer::completeRep(ExerciseState& state, bool good, float romScore,
                                   float stabilityScore, const std::string& mistake,
                                   const std::string& goodFeedback) {
    const auto now = std::chrono::steady_clock::now();
    float tempo = tempoScore(state, now);
    if (goalMode_ == GOAL_REHAB && tempo < 62.0f) {
        good = false;
    }

    state.reps += 1;
    if (good) {
        state.goodReps += 1;
        state.lastFeedback = goodFeedback;
    } else {
        state.badReps += 1;
        state.lastFeedback = tempo < 62.0f ? "Move slowly" : mistake;
        state.commonMistake = state.lastFeedback;
        state.commonMistakeCount += 1;
    }

    state.lastRomScore = romScore;
    state.lastStabilityScore = stabilityScore;
    state.lastTempoScore = tempo;
    state.lastFormScore = clamp(romScore * 0.45f + stabilityScore * 0.30f + tempo * 0.25f,
                                0.0f, 100.0f);
    state.lastRepAt = now;
    state.stage = STAGE_REST;
    state.minAngle = 999.0f;
    state.maxAngle = -999.0f;
    state.maxDrift = 0.0f;
    state.maxDeviation = 0.0f;
    state.stabilityPoints.clear();
}

float ExerciseAnalyzer::tempoScore(const ExerciseState& state,
                                   std::chrono::steady_clock::time_point now) const {
    float targetMs = goalMode_ == GOAL_REHAB ? 2200.0f : (goalMode_ == GOAL_MOBILITY ? 1800.0f : 1400.0f);
    float elapsedMs = static_cast<float>(
            std::chrono::duration_cast<std::chrono::milliseconds>(now - state.phaseStartedAt).count());
    if (elapsedMs <= 0.0f) {
        return 100.0f;
    }
    float error = std::fabs(elapsedMs - targetMs) / targetMs;
    return clamp(100.0f - error * 100.0f, 0.0f, 100.0f);
}

AnalyzerResult ExerciseAnalyzer::makeBaseResult(
        int exerciseId,
        const ExerciseState& state,
        int personCount,
        int warningCode,
        const std::string& feedback) const {
    AnalyzerResult result{};
    result.exerciseId = exerciseId;
    result.stageId = state.stage;
    result.repCount = state.reps;
    result.goodReps = state.goodReps;
    result.badReps = state.badReps;
    result.formScore = state.lastFormScore;
    result.rangeOfMotionScore = state.lastRomScore;
    result.stabilityScore = state.lastStabilityScore;
    result.tempoScore = state.lastTempoScore;
    result.warningCode = warningCode;
    result.personCount = personCount;
    result.goalMode = goalMode_;
    result.exerciseName = exerciseName(exerciseId);
    result.stageName = stageName(state.stage);

    if (warningCode == WARNING_MULTIPLE_PEOPLE) {
        result.feedback = "Multiple people detected";
    } else if (feedback.empty()) {
        result.feedback = state.lastFeedback;
    } else {
        result.feedback = goalPrefix() + feedback;
    }
    return result;
}

float ExerciseAnalyzer::clamp(float value, float low, float high) const {
    return std::max(low, std::min(high, value));
}

std::string ExerciseAnalyzer::exerciseName(int exerciseId) const {
    switch (exerciseId) {
        case EXERCISE_BICEP_CURL:
            return "Bicep Curl";
        case EXERCISE_LATERAL_RAISE:
            return "Lateral Raise";
        case EXERCISE_SQUAT:
            return "Squat";
        case EXERCISE_NECK_TURN:
            return "Neck Mobility";
        case EXERCISE_UNKNOWN:
            return "Unknown";
        default:
            return "Idle";
    }
}

std::string ExerciseAnalyzer::stageName(int stageId) const {
    switch (stageId) {
        case STAGE_UP:
            return "Up";
        case STAGE_LEFT:
            return "Left";
        case STAGE_RIGHT:
            return "Right";
        case STAGE_CENTER:
            return "Center";
        default:
            return "Ready";
    }
}

std::string ExerciseAnalyzer::goalPrefix() const {
    if (goalMode_ == GOAL_REHAB) {
        return "Rehab: ";
    }
    if (goalMode_ == GOAL_MOBILITY) {
        return "Mobility: ";
    }
    return "";
}

}  // namespace fitsense
