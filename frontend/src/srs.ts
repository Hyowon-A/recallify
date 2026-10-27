export function estimateNextInterval(grade: number, ease: number, repetitions: number, intervalHours: number): string {
  if (!Number.isInteger(grade) || grade < 1 || grade > 4) throw new RangeError("Grade must be between 1 and 4.");

  if (grade === 1) return formatInterval(repetitions === 0 ? 1 : 24);

  const nextRepetitions = repetitions + 1;
  const baseInterval = nextRepetitions === 1
    ? [12, 24, 48][grade - 2]
    : nextRepetitions === 2
      ? [72, 144, 288][grade - 2]
      : intervalHours * ease * (grade === 2 ? 0.8 : grade === 4 ? 1.3 : 1);
  return formatInterval(Math.min(baseInterval, 1440));
}

export function isStudyableSrsState(state: string): boolean {
  return state === "newC" || state === "due";
}

export function gradesForMcqAnswer(isCorrect: boolean): number[] {
  return isCorrect ? [2, 3, 4] : [1];
}

function formatInterval(hours: number): string {
  if (hours < 1) return `${Math.round(hours * 60)}m`;
  if (hours < 24) return `${hours.toFixed(1)}h`;
  const days = hours / 24;
  return days < 30 ? `${days.toFixed(1)}d` : `${(days / 30).toFixed(1)}mo`;
}
