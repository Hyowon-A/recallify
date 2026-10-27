import { describe, expect, it } from "vitest";
import { estimateNextInterval, gradesForMcqAnswer, isStudyableSrsState } from "./srs";

describe("SRS scheduling preview", () => {
  it("keeps Good from lowering the displayed interval and offers Easy longer spacing", () => {
    expect(estimateNextInterval(3, 2.5, 0, 1)).toBe("1.0d");
    expect(estimateNextInterval(4, 2.5, 0, 1)).toBe("2.0d");
    expect(estimateNextInterval(1, 2.5, 2, 1)).toBe("1.0d");
  });

  it("rejects grades outside 1 through 4", () => {
    expect(() => estimateNextInterval(5, 2.5, 0, 1)).toThrow(RangeError);
  });
});

describe("studyable SRS states", () => {
  it("includes new and due cards but leaves future learning cards out", () => {
    expect(isStudyableSrsState("newC")).toBe(true);
    expect(isStudyableSrsState("due")).toBe(true);
    expect(isStudyableSrsState("learn")).toBe(false);
  });
});

describe("MCQ answer grades", () => {
  it("forces Again for wrong answers and offers Hard, Good and Easy for correct answers", () => {
    expect(gradesForMcqAnswer(false)).toEqual([1]);
    expect(gradesForMcqAnswer(true)).toEqual([2, 3, 4]);
  });
});
