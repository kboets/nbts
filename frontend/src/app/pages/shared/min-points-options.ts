/** A choice of a minimum points dropdown. */
export interface MinPointsOption {
    label: string;
    value: number;
}

/** Lowest, highest and step of the minimum points dropdown. */
const MIN_POINTS_LOWEST = 100;
const MIN_POINTS_HIGHEST = 200;
const MIN_POINTS_STEP = 10;

/** 100, 110, ... 190, 200+: every choice is a minimum, the highest one is labeled as open-ended. */
export function minPointsOptions(lowest = MIN_POINTS_LOWEST, highest = MIN_POINTS_HIGHEST, step = MIN_POINTS_STEP): MinPointsOption[] {
    const options: MinPointsOption[] = [];
    for (let value = lowest; value <= highest; value += step) {
        options.push({ label: value === highest ? `${value}+` : `${value}`, value });
    }
    return options;
}
