# Event limits of the program settings and the limits used by each tracked entity sync (ANDROSDK-2443)

ALTER TABLE ProgramSetting ADD COLUMN repeatableEventsDownload INTEGER;
ALTER TABLE ProgramSetting ADD COLUMN repeatableEventDateDownload TEXT;
ALTER TABLE TrackedEntityInstanceSync ADD COLUMN eventLimitsHash INTEGER;
