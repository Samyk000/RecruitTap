package com.example.domain.usecases

import com.example.engine.MeetingProcessor

class ProcessMeetingUseCase(
    private val processor: MeetingProcessor
) {
    suspend operator fun invoke(
        meetingId: Long,
        onStatusUpdate: (String) -> Unit = {}
    ): Result<Unit> = processor.processMeeting(meetingId, onStatusUpdate)
}
